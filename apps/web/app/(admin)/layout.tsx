'use client';

import { useEffect, type ReactNode } from 'react';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import type { Role } from '@wo/shared';
import { ActiveFtPicker } from '@/components/ActiveFtPicker';
import { canOpen } from '@/lib/routes';
import { useSession } from '@/lib/session';

// Menu theo quyền (W02–W07, file 07). Quyền vào trang xem lib/routes.ts
const NAV: { href: string; label: string; roles: Role[] }[] = [
  { href: '/dashboard', label: 'Dashboard', roles: ['ADMIN', 'CD'] },
  { href: '/tickets', label: 'Danh sách WO', roles: ['ADMIN', 'CD'] },
  { href: '/schedules', label: 'Việc định kỳ', roles: ['ADMIN'] },
  { href: '/users', label: 'Nhân viên và thiết bị', roles: ['ADMIN'] },
  { href: '/upstream', label: 'Mô phỏng nguồn', roles: ['ADMIN', 'CD'] },
];

export default function AdminLayout({ children }: { children: ReactNode }) {
  const { user, logout, dataMode } = useSession();
  const router = useRouter();
  const pathname = usePathname();
  const allowed = !!user && canOpen(pathname, user.role);

  useEffect(() => {
    if (!user) router.replace('/login');
  }, [user, router]);

  // Luôn render {children} (Next kiểm tra instant navigation từng segment); chưa có phiên thì trang không gọi API
  if (!user)
    return (
      <main className="page">
        <p className="muted">Đang chuyển tới trang đăng nhập…</p>
        <div hidden>{children}</div>
      </main>
    );

  return (
    <div className="shell">
      <header className="topbar">
        <Link href="/" className="wordmark">
          Giao việc WO
        </Link>
        <div className="who">
          <span>
            {user.fullName} ({user.role})
          </span>
          {dataMode === 'FIXTURE' && <span className="badge">Dữ liệu mẫu</span>}
        </div>
        <button className="secondary" onClick={() => logout()}>
          Đăng xuất
        </button>
      </header>
      <nav className="sidenav" aria-label="Menu chính">
        {NAV.filter((n) => n.roles.includes(user.role)).map((n) => (
          <Link key={n.href} href={n.href} aria-current={pathname.startsWith(n.href) ? 'page' : undefined}>
            {n.label}
          </Link>
        ))}
        {/* ADMIN mở lịch sử từ dòng FT ở trang Nhân viên; CD không vào trang đó nên chọn FT ngay trên menu (W01) */}
        {user.role === 'CD' && (
          <label>
            Lịch sử làm việc FT
            <ActiveFtPicker value={Number(/^\/users\/(\d+)\/history/.exec(pathname)?.[1]) || undefined} onChange={(ft) => ft && router.push(`/users/${ft}/history`)} keepInactive />
          </label>
        )}
      </nav>
      <main className="page">
        {!allowed && <p className="error">Bạn không có quyền xem trang này.</p>}
        <div hidden={!allowed}>{children}</div>
      </main>
    </div>
  );
}
