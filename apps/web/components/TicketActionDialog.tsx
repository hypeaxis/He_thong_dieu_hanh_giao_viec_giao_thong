'use client';

import { useEffect, useRef, useState, type FormEvent } from 'react';
import { allowedActions, ApiError, formatDue, STATUS_LABEL, vnInputToIso, vnInputValue, type Action, type Wo, type WoDetail } from '@wo/shared';
import { ActiveFtPicker } from '@/components/ActiveFtPicker';
import { useSession } from '@/lib/session';

/** Bốn lệnh của CD trên màn chi tiết (file 07 W03) */
export type CdAction = Extract<Action, 'assign' | 'reject' | 'approve_ok' | 'approve_not_ok'>;

export const CD_ACTION_LABEL: Record<CdAction, string> = {
  assign: 'Tiếp nhận và giao',
  reject: 'Từ chối',
  approve_ok: 'Duyệt đóng',
  approve_not_ok: 'Không duyệt',
};

type Field = 'reason' | 'ftUserId' | 'dueAt' | 'form';
type Errors = Partial<Record<Field, string>>;

/**
 * Hộp thoại một lệnh. Bản nháp nằm ở đây, tách khỏi dữ liệu đang xem, nên tự làm mới 5 giây không xóa nội dung đang nhập.
 * stale: server đã có phiên bản mới hơn bản đang xem; phải xem bản mới rồi mới cho gửi.
 */
export function TicketActionDialog({
  wo,
  action,
  stale,
  onAdopt,
  onDone,
  onClose,
  reload,
}: {
  wo: WoDetail;
  action: CdAction;
  stale: boolean;
  onAdopt: () => void;
  onDone: (res: Pick<Wo, 'version' | 'status'>) => void;
  onClose: () => void;
  reload: () => void;
}) {
  const { api } = useSession();
  const ref = useRef<HTMLDialogElement>(null);
  const [reason, setReason] = useState('');
  // Không duyệt: chọn sẵn FT cũ (giả định câu #7); ô chọn tự bỏ nếu FT cũ không còn hoạt động
  const [ftUserId, setFtUserId] = useState<number | undefined>(action === 'approve_not_ok' ? (wo.ftUserId ?? undefined) : undefined);
  const [due, setDue] = useState('');
  const [errors, setErrors] = useState<Errors>({});
  const [busy, setBusy] = useState(false);

  // Không close() khi dọn dẹp: sự kiện close sẽ gọi onClose và đóng luôn hộp thoại vừa mở (StrictMode chạy effect 2 lần)
  useEffect(() => {
    if (ref.current && !ref.current.open) ref.current.showModal();
  }, []);

  // Người khác đã xử lý trước: bản mới không còn ở bước này, gửi nữa chỉ nhận 409
  const gone = !busy && !allowedActions(wo.status, 'CD').includes(action);
  const needsReason = action === 'reject' || action === 'approve_not_ok';
  const needsFt = action === 'assign' || action === 'approve_not_ok';
  const needsDue = action === 'assign' && wo.dueAt === null;

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (busy || stale || gone) return;
    const errs: Errors = {};
    const r = reason.trim();
    if (needsReason && (r.length < 1 || r.length > 500)) errs.reason = 'Nhập lý do (1–500 ký tự).';
    if (needsFt && !ftUserId) errs.ftUserId = 'Chọn FT đang hoạt động.';
    const dueAt = needsDue ? vnInputToIso(due) : null;
    if (needsDue && !dueAt) errs.dueAt = 'WO chưa có hạn, nhập hạn xử lý.';
    else if (dueAt && Date.parse(dueAt) <= Date.now()) errs.dueAt = 'Hạn phải sau giờ hiện tại.';
    setErrors(errs);
    if (Object.keys(errs).length) return;

    const expectedVersion = wo.version;
    setBusy(true);
    try {
      let res: Pick<Wo, 'version' | 'status'>;
      if (action === 'assign') {
        // WO đã có hạn: bỏ hẳn dueAt khỏi JSON, gửi lại hạn server trả 422 (04 mục 4)
        res = await api.assign(wo.ticketId, { expectedVersion, ftUserId: ftUserId!, ...(dueAt ? { dueAt } : {}) });
      } else if (action === 'reject') {
        res = await api.reject(wo.ticketId, { expectedVersion, reason: r });
      } else if (action === 'approve_ok') {
        res = await api.approve(wo.ticketId, { expectedVersion, decision: 'ok' });
      } else {
        res = await api.approve(wo.ticketId, { expectedVersion, decision: 'not_ok', reason: r, ftUserId: ftUserId! });
      }
      // close() để trình duyệt trả focus về nút đã mở hộp thoại
      ref.current?.close();
      onDone(res);
    } catch (err) {
      // Mọi lỗi đều không tự gửi lại; đọc lại WO để người dùng thấy trạng thái thật
      if (!(err instanceof ApiError) || err.status >= 500) {
        setErrors({ form: 'Chưa rõ kết quả (mất kết nối hoặc máy chủ lỗi). Đang đọc lại WO; kiểm tra trạng thái trước khi bấm lại.' });
        reload();
      } else if (err.status === 409) {
        setErrors({ form: `${err.body.message} WO đã đổi hoặc không còn ở bước này, xem bản mới rồi quyết định lại.` });
        reload();
      } else {
        const byField: Errors = {};
        for (const fe of err.body.fieldErrors) byField[(['reason', 'ftUserId', 'dueAt'].includes(fe.field) ? fe.field : 'form') as Field] = fe.message;
        setErrors(err.body.fieldErrors.length ? byField : { form: err.body.message });
      }
    } finally {
      setBusy(false);
    }
  }

  const err = (f: Field) =>
    errors[f] && (
      <span className="error" id={`act-${f}-error`}>
        {errors[f]}
      </span>
    );
  const aria = (f: Field) => ({ 'aria-invalid': !!errors[f], 'aria-describedby': errors[f] ? `act-${f}-error` : undefined });

  return (
    // Esc hoặc nút Hủy đều đóng; đóng là bỏ bản nháp. Đang gửi thì không đóng: lệnh không hủy được và lỗi trả về phải có chỗ hiện
    <dialog ref={ref} className="card" aria-labelledby="act-title" closedby={busy ? 'none' : undefined} onClose={onClose}>
      <form className="form" onSubmit={submit} noValidate>
        <h2 id="act-title">
          {CD_ACTION_LABEL[action]} {wo.woCode}
        </h2>
        {action === 'approve_ok' && <p>Đóng WO. Thao tác này kết thúc WO, không mở lại được.</p>}
        {needsFt && (
          <label>
            {action === 'assign' ? 'Giao cho FT' : 'Giao lại cho FT'} (bắt buộc)
            <ActiveFtPicker value={ftUserId} onChange={setFtUserId} />
            {action === 'approve_not_ok' && <span className="muted">FT đang làm: {wo.ftName ?? (wo.ftUserId ? `mã ${wo.ftUserId}` : '—')}. Chọn sẵn nếu còn hoạt động.</span>}
            {err('ftUserId')}
          </label>
        )}
        {action === 'assign' &&
          (needsDue ? (
            <label>
              Hạn xử lý, giờ Việt Nam (bắt buộc)
              <input type="datetime-local" value={due} onFocus={(e) => (e.currentTarget.min = vnInputValue())} onChange={(e) => setDue(e.target.value)} {...aria('dueAt')} />
              {err('dueAt')}
            </label>
          ) : (
            <p className="muted">Hạn xử lý: {formatDue(wo.dueAt)} (giữ nguyên khi giao).</p>
          ))}
        {needsReason && (
          <label>
            Lý do (bắt buộc)
            <textarea value={reason} onChange={(e) => setReason(e.target.value)} maxLength={500} rows={3} {...aria('reason')} />
            {err('reason')}
          </label>
        )}
        {stale && (
          <p className="error" role="alert">
            WO vừa thay đổi trên máy chủ.{' '}
            <button type="button" className="link" onClick={onAdopt}>
              Xem bản mới
            </button>{' '}
            rồi mới gửi lệnh.
          </p>
        )}
        {gone && !stale && (
          <p className="error" role="alert">
            WO đang ở bước “{STATUS_LABEL[wo.status]}”, không còn thực hiện được lệnh này.
          </p>
        )}
        {errors.form && !gone && (
          <p className="error" role="alert">
            {errors.form}
          </p>
        )}
        <div className="actions">
          <button type="submit" disabled={busy || stale || gone}>
            {busy ? 'Đang gửi…' : CD_ACTION_LABEL[action]}
          </button>
          <button type="button" className="secondary" disabled={busy} onClick={() => ref.current?.close()}>
            Hủy
          </button>
        </div>
      </form>
    </dialog>
  );
}
