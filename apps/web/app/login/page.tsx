'use client';

import { useState, type FormEvent } from 'react';
import { useRouter } from 'next/navigation';
import { ApiError, FIXTURE_PASSWORD } from '@wo/shared';
import { useSession } from '@/lib/session';

export default function LoginPage() {
  const { login, dataMode, expired } = useSession();
  const router = useRouter();
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const form = e.currentTarget;
    const f = new FormData(form);
    setBusy(true);
    setError(undefined);
    try {
      const u = await login(String(f.get('username')).trim(), String(f.get('password')));
      // Next giữ trạng thái trang đã rời; xóa mật khẩu để sau khi đăng xuất form không còn sẵn
      (form.elements.namedItem('password') as HTMLInputElement).value = '';
      if (u.role === 'FT') setError('Tài khoản FT dùng app trên điện thoại, không đăng nhập web.');
      else router.replace(u.role === 'CD' ? '/tickets?status=WAITING_CD' : '/dashboard');
    } catch (err) {
      // 422: tên hoặc mật khẩu sai độ dài, chắc chắn không phải tài khoản thật
      setError(err instanceof ApiError && [401, 422].includes(err.status) ? 'Sai tài khoản hoặc mật khẩu.' : 'Không kết nối được máy chủ. Thử lại.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="login">
      <form onSubmit={onSubmit} className="login-card">
        <p className="wordmark">Giao việc WO</p>
        <h1>Đăng nhập</h1>
        <label>
          Tài khoản
          <input name="username" autoComplete="username" required autoFocus />
        </label>
        <label>
          Mật khẩu
          <input name="password" type="password" autoComplete="current-password" required />
        </label>
        {expired && !error && (
          <p role="alert" className="error">
            Phiên đã hết hạn. Đăng nhập lại để làm tiếp.
          </p>
        )}
        {error && (
          <p role="alert" className="error">
            {error}
          </p>
        )}
        <button type="submit" disabled={busy}>{busy ? 'Đang đăng nhập…' : 'Đăng nhập'}</button>
        {dataMode === 'FIXTURE' && (
          <p className="muted">
            Dữ liệu mẫu: admin.demo hoặc cd.demo, mật khẩu {FIXTURE_PASSWORD}. Tải lại trang là mất phiên và dữ liệu đã sửa.
          </p>
        )}
      </form>
    </main>
  );
}
