'use client';

import { useEffect } from 'react';
import type { Api, User } from '@wo/shared';
import { useApiData } from '@/lib/session';

/** A03: mọi trang FT đang hoạt động (không chỉ 20 người đầu, file 07 W02) */
async function allActiveFt(api: Api, signal: AbortSignal): Promise<User[]> {
  const out: User[] = [];
  for (let page = 0; ; page++) {
    const p = await api.listUsers({ role: 'FT', isActive: true, page, size: 100 }, { signal });
    out.push(...p.items);
    if (p.items.length === 0 || out.length >= p.total) return out;
  }
}

/**
 * Chọn FT theo ID người, không gửi tên. Dùng cho bộ lọc danh sách, tạo tay, giao và không duyệt.
 * emptyLabel: nhãn của lựa chọn rỗng (ví dụ "Tất cả FT"); bỏ trống thì lựa chọn rỗng là "Chọn FT".
 * keepInactive: giữ giá trị FT không còn hoạt động (bộ lọc). Mặc định (form) bỏ chọn, vì server từ chối FT không hoạt động.
 */
export function ActiveFtPicker({
  value,
  onChange,
  emptyLabel = 'Chọn FT',
  required,
  id,
  keepInactive,
}: {
  value: number | undefined;
  onChange: (ftUserId: number | undefined) => void;
  emptyLabel?: string;
  required?: boolean;
  id?: string;
  keepInactive?: boolean;
}) {
  const { data, error } = useApiData(allActiveFt, []);
  const inactive = !!value && !!data && !data.some((u) => u.id === value);
  useEffect(() => {
    if (inactive && !keepInactive) onChange(undefined);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [inactive, keepInactive]);
  return (
    <select id={id} value={value ?? ''} required={required} onChange={(e) => onChange(e.target.value ? Number(e.target.value) : undefined)}>
      <option value="">{error ? 'Không tải được danh sách FT' : data ? emptyLabel : 'Đang tải FT…'}</option>
      {/* Lọc theo FT đã ngừng (URL cũ): vẫn hiện để không giả vờ là "Tất cả" */}
      {inactive && keepInactive && <option value={value}>FT mã {value} (không còn hoạt động)</option>}
      {data?.map((u) => (
        <option key={u.id} value={u.id}>
          {u.fullName} ({u.username})
        </option>
      ))}
    </select>
  );
}
