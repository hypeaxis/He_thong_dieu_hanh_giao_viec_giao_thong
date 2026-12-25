'use client';

import { useEffect, useRef, useState, type FormEvent } from 'react';
import { ApiError, type Priority, type Schedule } from '@wo/shared';
import { ActiveFtPicker } from '@/components/ActiveFtPicker';
import { Field } from '@/components/Field';
import { isUnknownResult, serverErrors } from '@/lib/form-errors';
import { changedFields, readSchedule, toDraft, type ScheduleDraft, type ScheduleErrors } from '@/lib/schedule-form';
import { useSession } from '@/lib/session';
import { PRIORITIES } from '@/lib/ticket-filter';

const FIELDS = ['title', 'priority', 'ftUserId', 'durationMinutes', 'cronExpr', 'isActive'] as const;

/**
 * Thêm (schedule trống) hoặc sửa lịch. latest: dòng mới nhất trong danh sách đang tự làm mới.
 * Lịch tự chạy cũng tăng version, nên bản mới hơn chỉ dùng khi người dùng bấm xem; ô đã sửa vẫn giữ.
 */
export function ScheduleDialog({ schedule, latest, onDone, onClose, reload }: { schedule?: Schedule; latest?: Schedule; onDone: (text: string) => void; onClose: () => void; reload: () => void }) {
  const { api } = useSession();
  const ref = useRef<HTMLDialogElement>(null);
  const [base, setBase] = useState(schedule);
  const [edit, setEdit] = useState<Partial<ScheduleDraft>>({}); // chỉ các ô người dùng đã sửa
  const [errors, setErrors] = useState<ScheduleErrors>({});
  const [busy, setBusy] = useState(false);
  const v: ScheduleDraft = { ...toDraft(base), ...edit };
  const set = (patch: Partial<ScheduleDraft>) => setEdit((e) => ({ ...e, ...patch }));
  const stale = !!base && !!latest && latest.version > base.version;

  // Không close() khi dọn dẹp, như TicketActionDialog
  useEffect(() => {
    if (ref.current && !ref.current.open) ref.current.showModal();
  }, []);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (busy || stale) return;
    const { req, errors } = readSchedule(v);
    setErrors(errors);
    if (!req) return;
    const changes = base && changedFields(base, req);
    if (changes && Object.keys(changes).length === 0) return setErrors({ form: 'Chưa có thay đổi nào.' });
    setBusy(true);
    try {
      const s = base ? await api.patchSchedule(base.id, { expectedVersion: base.version, ...changes }) : await api.createSchedule(req);
      ref.current?.close();
      onDone(`Đã ${base ? 'lưu' : 'thêm'} lịch “${s.title}”.`);
    } catch (err) {
      // Không tự gửi lại; đọc lại danh sách, nháp vẫn giữ
      if (isUnknownResult(err)) {
        setErrors({ form: 'Chưa rõ kết quả (mất kết nối hoặc máy chủ lỗi). Kiểm tra danh sách lịch trước khi bấm lại.' });
        reload();
      } else {
        setErrors(serverErrors(err, FIELDS));
        if ((err as ApiError).status === 409) reload();
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    // Đang lưu thì không đóng, như TicketActionDialog
    <dialog ref={ref} className="card" aria-labelledby="sch-title" closedby={busy ? 'none' : undefined} onClose={onClose}>
      <form className="form" onSubmit={submit} noValidate>
        <h2 id="sch-title">{base ? 'Sửa lịch' : 'Thêm lịch'}</h2>
        <Field label="Tên việc (bắt buộc)" error={errors.title}>
          {(aria) => <input value={v.title} onChange={(e) => set({ title: e.target.value })} maxLength={200} {...aria} />}
        </Field>
        <div className="row">
          <Field label="Ưu tiên (bắt buộc)" error={errors.priority}>
            {(aria) => (
              <select value={v.priority} onChange={(e) => set({ priority: e.target.value as Priority | '' })} {...aria}>
                <option value="">Chọn mức</option>
                {PRIORITIES.map((p) => (
                  <option key={p}>{p}</option>
                ))}
              </select>
            )}
          </Field>
          <Field label="Số phút xử lý (bắt buộc)" error={errors.durationMinutes}>
            {(aria) => <input inputMode="numeric" value={v.durationMinutes} onChange={(e) => set({ durationMinutes: e.target.value })} {...aria} />}
          </Field>
        </div>
        <Field label="FT nhận việc (bắt buộc)" error={errors.ftUserId}>
          {/* Giữ FT đã khóa để thấy lịch đang trỏ vào ai; server từ chối nếu vẫn lưu FT đó */}
          {() => <ActiveFtPicker value={v.ftUserId} onChange={(ftUserId) => set({ ftUserId })} keepInactive />}
        </Field>
        <Field label="Lịch chạy, cron 6 phần theo giờ Việt Nam (bắt buộc)" error={errors.cronExpr} hint="Giây phút giờ ngày tháng thứ. Ví dụ 0 30 8 * * * là 08:30 hằng ngày.">
          {(aria) => <input value={v.cronExpr} onChange={(e) => set({ cronExpr: e.target.value })} maxLength={120} spellCheck={false} {...aria} />}
        </Field>
        <label className="check">
          <input type="checkbox" checked={v.isActive} onChange={(e) => set({ isActive: e.target.checked })} />
          Bật lịch
        </label>
        {stale && (
          <p className="error" role="alert">
            Lịch vừa thay đổi trên máy chủ (có thể do vừa tự chạy).{' '}
            <button type="button" className="link" onClick={() => (setBase(latest), setErrors({}))}>
              Xem bản mới
            </button>{' '}
            rồi mới lưu. Các ô bạn đã sửa được giữ.
          </p>
        )}
        {errors.form && (
          <p className="error" role="alert">
            {errors.form}
          </p>
        )}
        <div className="actions">
          <button type="submit" disabled={busy || stale}>
            {busy ? 'Đang lưu…' : 'Lưu'}
          </button>
          <button type="button" className="secondary" disabled={busy} onClick={() => ref.current?.close()}>
            Hủy
          </button>
        </div>
      </form>
    </dialog>
  );
}
