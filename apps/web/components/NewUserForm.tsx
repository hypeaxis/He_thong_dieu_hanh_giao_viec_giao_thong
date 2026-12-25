'use client';

import { useRef, useState, type FormEvent } from 'react';
import { ApiError, type CreateUserRequest, type User } from '@wo/shared';
import { Field } from '@/components/Field';
import { isUnknownResult, serverErrors } from '@/lib/form-errors';
import { useSession } from '@/lib/session';

const FIELDS = ['username', 'fullName', 'phone', 'role', 'password'] as const;
type Errors = Partial<Record<(typeof FIELDS)[number] | 'form', string>>;
const EMPTY = { username: '', fullName: '', phone: '', role: 'FT' as CreateUserRequest['role'], password: '' };

/** A04: ADMIN thêm CD hoặc FT. Không có sửa quyền, khóa hay xóa người (W06) */
export function NewUserForm({ onDone, onCancel, reload }: { onDone: (u: User) => void; onCancel: () => void; reload: () => void }) {
  const { api } = useSession();
  const [f, setF] = useState(EMPTY);
  const [errors, setErrors] = useState<Errors>({});
  const [busy, setBusy] = useState(false);
  const sending = useRef(false);
  const set = (patch: Partial<typeof EMPTY>) => setF((x) => ({ ...x, ...patch }));

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (sending.current) return;
    const username = f.username.trim().toLowerCase(), fullName = f.fullName.trim(), phone = f.phone.trim();
    const errs: Errors = {};
    if (!/^[a-z0-9._-]{3,64}$/.test(username)) errs.username = 'Dùng 3–64 ký tự: chữ không dấu, chữ số, chấm, gạch ngang, gạch dưới.';
    if (fullName.length < 1 || fullName.length > 160) errs.fullName = 'Nhập họ tên (1–160 ký tự).';
    if (phone.length > 32) errs.phone = 'Số điện thoại tối đa 32 ký tự.';
    if (f.password.length < 12 || f.password.length > 128) errs.password = 'Mật khẩu từ 12 đến 128 ký tự.';
    setErrors(errs);
    if (Object.keys(errs).length) return;
    sending.current = true;
    setBusy(true);
    try {
      onDone(await api.createUser({ username, fullName, role: f.role, password: f.password, ...(phone ? { phone } : {}) }));
    } catch (err) {
      if (isUnknownResult(err)) {
        setErrors({ form: 'Chưa rõ kết quả (mất kết nối hoặc máy chủ lỗi). Kiểm tra danh sách trước khi bấm lại.' });
        reload();
      } else if ((err as ApiError).body.code === 'USERNAME_TAKEN') setErrors({ username: (err as ApiError).body.message });
      else setErrors(serverErrors(err, FIELDS));
    } finally {
      sending.current = false;
      setBusy(false);
    }
  }

  return (
    <form className="form card" onSubmit={submit} noValidate>
      <h2>Thêm nhân viên</h2>
      <div className="row">
        <Field label="Tên đăng nhập (bắt buộc)" error={errors.username}>
          {(aria) => <input value={f.username} onChange={(e) => set({ username: e.target.value })} maxLength={64} autoComplete="off" autoCapitalize="none" placeholder="Ví dụ ft.c" {...aria} />}
        </Field>
        <Field label="Vai trò (bắt buộc)" error={errors.role}>
          {(aria) => (
            <select value={f.role} onChange={(e) => set({ role: e.target.value as CreateUserRequest['role'] })} {...aria}>
              <option value="FT">FT (nhân viên hiện trường)</option>
              <option value="CD">CD (điều phối)</option>
            </select>
          )}
        </Field>
      </div>
      <div className="row">
        <Field label="Họ tên (bắt buộc)" error={errors.fullName}>
          {(aria) => <input value={f.fullName} onChange={(e) => set({ fullName: e.target.value })} maxLength={160} {...aria} />}
        </Field>
        <Field label="Số điện thoại" error={errors.phone}>
          {(aria) => <input type="tel" value={f.phone} onChange={(e) => set({ phone: e.target.value })} maxLength={32} {...aria} />}
        </Field>
      </div>
      <Field label="Mật khẩu (bắt buộc)" error={errors.password} hint="Từ 12 ký tự.">
        {(aria) => <input type="password" value={f.password} onChange={(e) => set({ password: e.target.value })} maxLength={128} autoComplete="new-password" {...aria} />}
      </Field>
      {errors.form && (
        <p className="error" role="alert">
          {errors.form}
        </p>
      )}
      <div className="actions">
        <button type="submit" disabled={busy}>
          {busy ? 'Đang thêm…' : 'Thêm nhân viên'}
        </button>
        <button type="button" className="secondary" disabled={busy} onClick={onCancel}>
          Hủy
        </button>
      </div>
    </form>
  );
}
