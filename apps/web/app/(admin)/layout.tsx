'use client';

import { useEffect, type ReactNode } from 'react';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import type { Role } from '@wo/shared';
import { canOpen } from '@/lib/routes';
import { useSession } from '@/lib/session';

// Menu theo quyền; thêm mục khi làm xong màn tương ứng (W02–W07, file 07). Quyền vào trang xem lib/routes.ts
const NAV: { href: string; label: string; roles: Role[] }[] = [
  { href: '/dashboard', label: 'Dashboard', roles: ['ADMIN', 'CD'] },
  { href: '/tickets', label: 'Danh sách WO', roles: ['ADMIN', 'CD'] },
  { href: '/users', label: 'Nhân viên và thiết bị', roles: ['ADMIN'] },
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
      </nav>
      <main className="page">
        {!allowed && <p className="error">Bạn không có quyền xem trang này.</p>}
        <div hidden={!allowed}>{children}</div>
      </main>
    </div>
  );
}
