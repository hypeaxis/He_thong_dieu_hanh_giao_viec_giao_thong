'use client';

import { Suspense, useState, type FormEvent } from 'react';
import Link from 'next/link';
import { usePathname, useRouter, useSearchParams } from 'next/navigation';
import { formatDue, isOverdue, SOURCE_LABEL, STATUS_LABEL, toQuery, type Priority, type Source, type Status, type TicketFilter, type Wo } from '@wo/shared';
import { ActiveFtPicker } from '@/components/ActiveFtPicker';
import { LoadState } from '@/lib/load-state';
import { useApiData, useSession } from '@/lib/session';
import { PRIORITIES, readFilter } from '@/lib/ticket-filter';

const SIZE = 20;
const STATUSES = Object.keys(STATUS_LABEL) as Status[];
const SOURCES = Object.keys(SOURCE_LABEL) as Source[];

/** Định kỳ tự sinh có scheduledAt, Chạy ngay thì null (file 07 W02) */
function sourceText(w: Wo) {
  return w.source === 'SCHEDULED' && !w.scheduledAt ? 'Định kỳ (chạy ngay)' : SOURCE_LABEL[w.source];
}

function TicketTable() {
  const sp = useSearchParams();
  const router = useRouter();
  const pathname = usePathname();
  const filter = readFilter(sp);
  const page = filter.page ?? 0;
  const key = sp.toString();
  const { data, error, loading, reload } = useApiData((api, signal) => api.listTickets({ ...filter, page, size: SIZE }, { signal }), [key], 5000);

  // Đổi bộ lọc thì về trang 0; chỉ đổi trang thì giữ bộ lọc
  const go = (patch: Partial<TicketFilter>) => router.push(pathname + toQuery({ ...filter, page: undefined, ...patch }));

  const statusValue = filter.status?.join(',') ?? '';
  const pages = data ? Math.max(1, Math.ceil(data.total / SIZE)) : 1;

  return (
    <>
      <div className="filters">
        <label>
          Trạng thái
          <select value={statusValue} onChange={(e) => go({ status: e.target.value ? (e.target.value.split(',') as Status[]) : undefined })}>
            <option value="">Tất cả</option>
            {/* Tổ hợp từ Dashboard, ví dụ hàng chờ CD = Chờ CD + Chờ phê duyệt */}
            {(filter.status?.length ?? 0) > 1 && <option value={statusValue}>{filter.status!.map((s) => STATUS_LABEL[s]).join(' + ')}</option>}
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {STATUS_LABEL[s]}
              </option>
            ))}
          </select>
        </label>
        <label>
          Nguồn
          <select value={filter.source ?? ''} onChange={(e) => go({ source: (e.target.value as Source) || undefined })}>
            <option value="">Tất cả</option>
            {SOURCES.map((s) => (
              <option key={s} value={s}>
                {SOURCE_LABEL[s]}
              </option>
            ))}
          </select>
        </label>
        <label>
          Ưu tiên
          <select value={filter.priority ?? ''} onChange={(e) => go({ priority: (e.target.value as Priority) || undefined })}>
            <option value="">Tất cả</option>
            {PRIORITIES.map((p) => (
              <option key={p}>{p}</option>
            ))}
          </select>
        </label>
        <label>
          FT được giao
          <ActiveFtPicker value={filter.ftUserId} onChange={(ftUserId) => go({ ftUserId })} emptyLabel="Tất cả" keepInactive />
        </label>
        <label>
          Sắp xếp
          <select value={filter.sort ?? ''} onChange={(e) => go({ sort: e.target.value === 'createdAt,desc' ? 'createdAt,desc' : undefined })}>
            <option value="">Ưu tiên, rồi hạn</option>
            <option value="createdAt,desc">Mới tạo trước</option>
          </select>
        </label>
        <label className="check">
          <input type="checkbox" checked={!!filter.overdue} onChange={(e) => go({ overdue: e.target.checked || undefined })} />
          Chỉ WO quá hạn
        </label>
        <WoCodeSearch key={filter.woCode ?? ''} initial={filter.woCode ?? ''} onSearch={(woCode) => go({ woCode: woCode || undefined })} />
        {key && (
          <button className="secondary" onClick={() => router.push(pathname)}>
            Bỏ lọc
          </button>
        )}
      </div>

      {data && <p className="muted">{data.total} WO · tự làm mới mỗi 5 giây</p>}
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
                  <td>
                    <Link className="rowlink" href={`/tickets/${w.ticketId}`}>{w.woCode}</Link>
                  </td>
                  <td>{w.title}</td>
                  <td>{sourceText(w)}</td>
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
      {data && (pages > 1 || page > 0) && (
        <nav className="pager" aria-label="Phân trang">
          {/* Trang vượt quá tổng (URL cũ, hoặc tự làm mới làm bớt WO) thì Trang trước về trang cuối còn dữ liệu */}
          <button className="secondary" disabled={page === 0} onClick={() => go({ page: Math.min(page, pages) - 1 || undefined })}>
            Trang trước
          </button>
          <span>
            Trang {page + 1}/{pages}
          </span>
          <button className="secondary" disabled={page + 1 >= pages} onClick={() => go({ page: page + 1 })}>
            Trang sau
          </button>
        </nav>
      )}
    </>
  );
}

/** Tìm theo mã WO khi bấm Tìm hoặc Enter, không đẩy URL mỗi lần gõ */
function WoCodeSearch({ initial, onSearch }: { initial: string; onSearch: (woCode: string) => void }) {
  const [text, setText] = useState(initial);
  const submit = (e: FormEvent) => {
    e.preventDefault();
    onSearch(text.trim());
  };
  return (
    <form className="search" onSubmit={submit} role="search">
      <label>
        Mã WO
        <input value={text} onChange={(e) => setText(e.target.value)} placeholder="Ví dụ WO-000101" maxLength={40} />
      </label>
      <button type="submit">Tìm</button>
    </form>
  );
}

export default function TicketsPage() {
  const { user } = useSession();
  return (
    <>
      <div className="page-head">
        <h1>Danh sách WO</h1>
        {user?.role === 'CD' && (
          <Link className="button" href="/tickets/new">
            Tạo WO
          </Link>
        )}
      </div>
      <Suspense fallback={<p className="muted">Đang tải…</p>}>
        <TicketTable />
      </Suspense>
    </>
  );
}
