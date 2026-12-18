'use client';

import { useEffect, type ReactNode } from 'react';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import type { Role } from '@wo/shared';
import { useSession } from '@/lib/session';

// Menu theo quyền; thêm mục khi làm xong màn tương ứng (W02–W07, file 07)
const NAV: { href: string; label: string; roles: Role[] }[] = [
  { href: '/dashboard', label: 'Dashboard', roles: ['ADMIN', 'CD'] },
  { href: '/tickets', label: 'Danh sách WO', roles: ['ADMIN', 'CD'] },
];

export default function AdminLayout({ children }: { children: ReactNode }) {
  const { user, logout, dataMode } = useSession();
  const router = useRouter();
  const pathname = usePathname();
  const allowed = !!user && NAV.some((n) => pathname.startsWith(n.href) && n.roles.includes(user.role));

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
    <>
      <header className="topbar">
        <strong>Giao việc WO</strong>
        <nav>
          {NAV.filter((n) => n.roles.includes(user.role)).map((n) => (
            <Link key={n.href} href={n.href} aria-current={pathname.startsWith(n.href) ? 'page' : undefined}>
              {n.label}
            </Link>
          ))}
        </nav>
        <span className="muted">
          {user.fullName} ({user.role}){dataMode === 'FIXTURE' && ' · dữ liệu mẫu'}
        </span>
        <button className="link" onClick={() => logout()}>
          Đăng xuất
        </button>
      </header>
      <main className="page">
        {!allowed && <p className="error">Bạn không có quyền xem trang này.</p>}
        <div hidden={!allowed}>{children}</div>
      </main>
    </>
  );
}
