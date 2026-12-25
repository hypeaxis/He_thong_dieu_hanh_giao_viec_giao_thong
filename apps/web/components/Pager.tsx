/** Nút chuyển trang dùng chung; ẩn khi chỉ có một trang. page tính từ 0 */
export function Pager({ page, size, total, onPage }: { page: number; size: number; total: number; onPage: (page: number) => void }) {
  const pages = Math.max(1, Math.ceil(total / size));
  if (pages === 1 && page === 0) return null;
  return (
    <nav className="pager" aria-label="Phân trang">
      {/* Trang vượt quá tổng (URL cũ, hoặc tự làm mới làm bớt dòng) thì Trang trước về trang cuối còn dữ liệu */}
      <button className="secondary" disabled={page === 0} onClick={() => onPage(Math.min(page, pages) - 1)}>
        Trang trước
      </button>
      <span>
        Trang {page + 1}/{pages}
      </span>
      <button className="secondary" disabled={page + 1 >= pages} onClick={() => onPage(page + 1)}>
        Trang sau
      </button>
    </nav>
  );
}
