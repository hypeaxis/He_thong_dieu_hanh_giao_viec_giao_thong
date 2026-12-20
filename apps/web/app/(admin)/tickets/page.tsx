'use client';

import { Suspense } from 'react';
import { useSearchParams } from 'next/navigation';
import { formatDue, isOverdue, SOURCE_LABEL, STATUS_LABEL, type Priority, type Source, type Status, type TicketFilter } from '@wo/shared';
import { LoadState } from '@/lib/load-state';
import { useApiData } from '@/lib/session';

// W01: bảng đọc T02 theo bộ lọc trên URL (Dashboard và đăng nhập CD mở vào đây).
// Bộ lọc, tìm mã, sắp xếp, phân trang, tạo tay và làm mới 5 giây thuộc W02.
function TicketTable() {
  const sp = useSearchParams();
  const key = sp.toString();
  const filter: TicketFilter = {
    status: sp.get('status')?.split(',') as Status[] | undefined,
    priority: (sp.get('priority') as Priority) ?? undefined,
    source: (sp.get('source') as Source) ?? undefined,
    overdue: sp.get('overdue') === 'true' || undefined,
    size: 100,
  };
  const { data, error, loading, reload } = useApiData((api, signal) => api.listTickets(filter, { signal }), [key]);

  return (
    <>
      <p className="muted">
        {key ? `Lọc: ${decodeURIComponent(key)}` : 'Tất cả WO'}
        {data && ` · ${data.total} WO`}
      </p>
      <LoadState loading={loading && !data} error={error} onRetry={reload} />
      {data && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Mã</th>
                <th>Tiêu đề</th>
                <th>Nguồn</th>
                <th>Ưu tiên</th>
                <th>FT được giao</th>
                <th>Trạng thái</th>
                <th>Hạn</th>
              </tr>
            </thead>
            <tbody>
              {data.items.map((w) => (
                <tr key={w.ticketId}>
                  <td>{w.woCode}</td>
                  <td>{w.title}</td>
                  <td>{SOURCE_LABEL[w.source]}</td>
                  <td>{w.priority}</td>
                  <td>{w.ftName ?? '—'}</td>
                  <td>{STATUS_LABEL[w.status]}</td>
                  <td className={isOverdue(w) ? 'error' : undefined}>
                    {formatDue(w.dueAt)}
                    {isOverdue(w) && ' (quá hạn)'}
                  </td>
                </tr>
              ))}
              {data.items.length === 0 && (
                <tr>
                  <td colSpan={7} className="muted">
                    Không có WO nào.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}

export default function TicketsPage() {
  return (
    <>
      <h1>Danh sách WO</h1>
      <Suspense fallback={<p className="muted">Đang tải…</p>}>
        <TicketTable />
      </Suspense>
    </>
  );
}
