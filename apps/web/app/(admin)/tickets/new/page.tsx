'use client';

import { useRef, useState, type FormEvent } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { ApiError, vnInputToIso, vnInputValue, type CreateTicketRequest, type Priority } from '@wo/shared';
import { ActiveFtPicker } from '@/components/ActiveFtPicker';
import { useSession } from '@/lib/session';
import { PRIORITIES } from '@/lib/ticket-filter';
import { uuidV4 } from '@/lib/uuid';

type Field = keyof CreateTicketRequest;
type Errors = Partial<Record<Field | 'form', string>>;

const EMPTY = { title: '', description: '', targetObject: '', priority: '' as Priority | '', due: '', ftUserId: undefined as number | undefined };
type Draft = typeof EMPTY;

/** Giới hạn theo hợp đồng T01 (04 mục 4); server vẫn kiểm lại */
function toRequest(f: Draft): { req?: CreateTicketRequest; errors: Errors } {
  const errors: Errors = {};
  const title = f.title.trim();
  if (title.length < 1 || title.length > 200) errors.title = 'Nhập tiêu đề (1–200 ký tự).';
  if (!f.priority) errors.priority = 'Chọn mức ưu tiên.';
  const dueAt = vnInputToIso(f.due);
  if (!dueAt) errors.dueAt = 'Nhập hạn xử lý.';
  else if (Date.parse(dueAt) <= Date.now()) errors.dueAt = 'Hạn phải sau giờ hiện tại.';
  if (f.description.trim().length > 2000) errors.description = 'Mô tả tối đa 2.000 ký tự.';
  if (f.targetObject.trim().length > 160) errors.targetObject = 'Đối tượng tối đa 160 ký tự.';
  if (Object.keys(errors).length) return { errors };
  const req: CreateTicketRequest = { title, priority: f.priority as Priority, dueAt: dueAt! };
  if (f.description.trim()) req.description = f.description.trim();
  if (f.targetObject.trim()) req.targetObject = f.targetObject.trim();
  if (f.ftUserId) req.ftUserId = f.ftUserId;
  return { req, errors };
}

export default function NewTicketPage() {
  const { api } = useSession();
  const router = useRouter();
  const [draft, setDraft] = useState(EMPTY);
  const [errors, setErrors] = useState<Errors>({});
  const [busy, setBusy] = useState(false);
  // Một khóa cho một ý định tạo: gửi lại sau mất phản hồi dùng đúng khóa này nên server không tạo trùng
  const key = useRef<string | null>(null);
  const sending = useRef(false);

  const set = <K extends keyof Draft>(k: K, v: Draft[K]) => setDraft((d) => ({ ...d, [k]: v }));

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (sending.current) return; // chặn bấm đúp trước khi nút kịp khóa
    const { req, errors } = toRequest(draft);
    setErrors(errors);
    if (!req) return;
    sending.current = true;
    setBusy(true);
    key.current ??= uuidV4();
    try {
      // Thành công mở thẳng chi tiết (file 07 W02); replace để Back về danh sách, không về form đã gửi
      const wo = await api.createTicket(req, key.current);
      // Next giữ trạng thái trang đã rời: xóa form và khóa, lần mở sau là ý định tạo mới
      key.current = null;
      setDraft(EMPTY);
      router.replace(`/tickets/${wo.ticketId}`);
      return;
    } catch (err) {
      if (!(err instanceof ApiError) || err.status >= 500) {
        // Chưa rõ server đã ghi hay chưa: giữ khóa để lần gửi lại không tạo trùng
        setErrors({ form: 'Chưa rõ kết quả (mất kết nối hoặc máy chủ lỗi). Bấm Tạo WO để gửi lại, hệ thống không tạo trùng.' });
      } else {
        // Server đã trả lời rõ là không tạo: lần gửi sau là ý định mới
        key.current = null;
        if (err.body.code === 'KEY_REUSED') {
          setErrors({ form: 'Lần gửi trước có thể đã tạo WO với nội dung cũ. Kiểm tra Danh sách WO trước khi tạo lại.' });
        } else {
          const byField: Errors = {};
          for (const fe of err.body.fieldErrors) byField[fe.field as Field] = fe.message;
          setErrors(err.body.fieldErrors.length ? byField : { form: err.body.message });
        }
      }
    } finally {
      sending.current = false;
      setBusy(false);
    }
  }

  const err = (f: Field) =>
    errors[f] && (
      <span className="error" id={`${f}-error`}>
        {errors[f]}
      </span>
    );
  const aria = (f: Field) => ({ 'aria-invalid': !!errors[f], 'aria-describedby': errors[f] ? `${f}-error` : undefined });

  return (
    <>
      <h1>Tạo WO tay</h1>
      <form className="form card" onSubmit={submit} noValidate>
        <label>
          Tiêu đề (bắt buộc)
          <input value={draft.title} onChange={(e) => set('title', e.target.value)} maxLength={200} {...aria('title')} />
          {err('title')}
        </label>
        <label>
          Mô tả
          <textarea value={draft.description} onChange={(e) => set('description', e.target.value)} maxLength={2000} rows={4} {...aria('description')} />
          {err('description')}
        </label>
        <label>
          Đối tượng (trạm, thiết bị)
          <input value={draft.targetObject} onChange={(e) => set('targetObject', e.target.value)} maxLength={160} placeholder="Ví dụ BTS_HN_01" {...aria('targetObject')} />
          {err('targetObject')}
        </label>
        <div className="row">
          <label>
            Ưu tiên (bắt buộc)
            <select value={draft.priority} onChange={(e) => set('priority', e.target.value as Priority)} {...aria('priority')}>
              <option value="">Chọn mức</option>
              {PRIORITIES.map((p) => (
                <option key={p}>{p}</option>
              ))}
            </select>
            {err('priority')}
          </label>
          <label>
            Hạn xử lý, giờ Việt Nam (bắt buộc)
            <input type="datetime-local" value={draft.due} onFocus={(e) => (e.currentTarget.min = vnInputValue())} onChange={(e) => set('due', e.target.value)} {...aria('dueAt')} />
            {err('dueAt')}
          </label>
        </div>
        <label>
          Giao cho FT
          <ActiveFtPicker value={draft.ftUserId} onChange={(v) => set('ftUserId', v)} emptyLabel="Chưa giao (vào hàng chờ CD)" />
          <span className="muted">Chọn FT thì WO vào thẳng Chờ FT nhận và gửi thông báo ngay.</span>
          {err('ftUserId')}
        </label>
        {errors.form && (
          <p className="error" role="alert">
            {errors.form}
          </p>
        )}
        <div className="actions">
          <button type="submit" disabled={busy}>
            {busy ? 'Đang tạo…' : 'Tạo WO'}
          </button>
          <Link href="/tickets" className="muted">
            Hủy
          </Link>
        </div>
      </form>
    </>
  );
}
