import type { Role } from '@wo/shared';

// Quyền vào trang theo 9 màn của file 07 mục 1. Dòng đầu tiên khớp sẽ quyết định,
// nên route con đứng trước route cha (lịch sử FT mở cho CD dù /users chỉ dành cho ADMIN).
// Đây chỉ là chặn giao diện; BE vẫn kiểm quyền từng API bằng JWT.
const ROUTES: [RegExp, Role[]][] = [
  [/^\/tickets\/new\/?$/, ['CD']],
  [/^\/users\/\d+\/history\/?$/, ['ADMIN', 'CD']],
  [/^\/users(\/|$)/, ['ADMIN']],
  [/^\/schedules(\/|$)/, ['ADMIN']],
  [/^\/(dashboard|tickets|upstream)(\/|$)/, ['ADMIN', 'CD']],
];

/** Route không có trong bảng thì không cho vào */
export function canOpen(pathname: string, role: Role): boolean {
  return ROUTES.find(([re]) => re.test(pathname))?.[1].includes(role) ?? false;
}
