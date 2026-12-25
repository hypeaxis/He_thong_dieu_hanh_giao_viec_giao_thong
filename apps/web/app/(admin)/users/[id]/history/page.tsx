'use client';

import { Fragment, useState, type FormEvent } from 'react';
import Link from 'next/link';
import { useParams, useRouter, useSearchParams } from 'next/navigation';
import { formatDuration, formatTime, STATUS_LABEL, toQuery, vnInputValue, type HistoryRow } from '@wo/shared';
import { ActiveFtPicker } from '@/components/ActiveFtPicker';
import { Field } from '@/components/Field';
import { dayErrors, readHistoryFilter } from '@/lib/history-filter';
import { LoadState } from '@/lib/load-state';
import { useApiData, useSession } from '@/lib/session';

const SIZE = 20;

/** W07: ADMIN và CD xem lịch sử làm việc của một FT. FT đã ngừng hoạt động vẫn mở được qua URL đã biết */
export default function HistoryPage() {
  const { id } = useParams<{ id: string }>();
  const { user } = useSession();
  // Chỉ dựng khi đã có phiên: ngày mặc định đọc đồng hồ, không được chạy lúc Next dựng trước trang
  if (!user) return null;
  if (!/^[1-9]\d{0,14}$/.test(id)) return <p className="error">Mã nhân viên không hợp lệ.</p>;
  return <History ftUserId={Number(id)} />;
}

function History({ ftUserId }: { ftUserId: number }) {
  const router = useRouter();
  const { from, to, page } = readHistoryFilter(useSearchParams(), vnInputValue().slice(0, 10));
  // Đổi FT hoặc đổi ngày thì về trang 0; bộ lọc nằm ở URL nên Back từ chi tiết WO giữ nguyên
  const go = (p: { ft?: number; from?: string; to?: string; page?: number }) =>
    router.push(`/users/${p.ft ?? ftUserId}/history` + toQuery({ from: p.from ?? from, to: p.to ?? to, page: p.page || undefined }));

  return (
    <>
      <h1>Lịch sử làm việc FT</h1>
      <div className="filters">
        <label>
          Nhân viên
          <ActiveFtPicker value={ftUserId} onChange={(ft) => ft && go({ ft })} keepInactive />
        </label>
        <DayRange key={from + to} from={from} to={to} onApply={(from, to) => go({ from, to })} />
      </div>
      <p className="muted">Lọc theo ngày giao, tính cả tạm dừng, không tính chờ duyệt.</p>
      {from > to ? <p className="error">Từ ngày phải trước hoặc bằng đến ngày.</p> : <HistoryTable ftUserId={ftUserId} from={from} to={to} page={page} onPage={(page) => go({ page })} />}
    </>
  );
}

function DayRange({ from, to, onApply }: { from: string; to: string; onApply: (from: string, to: string) => void }) {
  const [f, setF] = useState(from);
  const [t, setT] = useState(to);
  const [errors, setErrors] = useState<{ from?: string; to?: string }>({});
  const submit = (e: FormEvent) => {
    e.preventDefault();
    const errs = dayErrors(f, t);
    setErrors(errs);
    if (!errs.from && !errs.to) onApply(f, t);
  };
  return (
    <form className="search" onSubmit={submit} noValidate>
      <Field label="Từ ngày" error={errors.from}>
        {(aria) => <input type="date" value={f} onChange={(e) => setF(e.target.value)} {...aria} />}
      </Field>
      <Field label="Đến ngày" error={errors.to}>
        {(aria) => <input type="date" value={t} onChange={(e) => setT(e.target.value)} {...aria} />}
      </Field>
      <button type="submit">Xem</button>
    </form>
  );
}

function HistoryTable({ ftUserId, from, to, page, onPage }: { ftUserId: number; from: string; to: string; page: number; onPage: (page: number) => void }) {
  const { data, error, loading, reload } = useApiData((api, signal) => api.getFtHistory(ftUserId, { from, to, page, size: SIZE }, { signal }), [ftUserId, from, to, page]);
  const [open, setOpen] = useState<number | null>(null); // ticketId của dòng đang mở rộng
  if (!data) return <LoadState loading={loading} error={error} onRetry={reload} />;
  const pages = Math.max(1, Math.ceil(data.total / SIZE));
  return (
    <>
      <p className="muted">{data.total} WO được giao trong khoảng này</p>
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Mã</th>
              <th>Các lượt</th>
              <th>Tiêu đề</th>
              <th>Được giao</th>
              <th>Tiếp nhận</th>
              <th>Hoàn thành</th>
              <th>Đóng</th>
              <th>Thời gian xử lý</th>
              <th>Bị không duyệt</th>
              <th>Trạng thái</th>
              <th>Lý do từ chối</th>
            </tr>
          </thead>
          <tbody>
            {data.items.length === 0 && (
              <tr>
                <td colSpan={11} className="muted">
                  Không có WO nào được giao trong khoảng này.
                </td>
              </tr>
            )}
            {data.items.map((r) => (
              <Fragment key={r.ticketId}>
                <tr>
                  <td>
                    <Link href={`/tickets/${r.ticketId}`}>{r.woCode}</Link>
                  </td>
                  <td>
                    <button className="link" aria-expanded={open === r.ticketId} onClick={() => setOpen(open === r.ticketId ? null : r.ticketId)}>
                      {open === r.ticketId ? 'Thu gọn' : `Xem ${r.attempts.length} lượt`}
                    </button>
                  </td>
                  <td>{r.title}</td>
                  <td>{formatTime(r.assignedAt)}</td>
                  <td>{formatTime(r.acceptedAt)}</td>
                  <td>{formatTime(r.completedAt)}</td>
                  <td>{formatTime(r.closedAt)}</td>
                  <td>{formatDuration(r.processingSeconds)}</td>
                  <td>{r.reworkCount}</td>
                  <td>{STATUS_LABEL[r.status]}</td>
                  <td>{r.rejectionReason ?? '—'}</td>
                </tr>
                {open === r.ticketId && (
                  <tr>
                    <td colSpan={11}>
                      <Attempts row={r} />
                    </td>
                  </tr>
                )}
              </Fragment>
            ))}
          </tbody>
        </table>
      </div>
      {(pages > 1 || page > 0) && (
        <nav className="pager" aria-label="Phân trang">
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
      )}
    </>
  );
}

/** Từng lượt theo số lượt tăng dần. Lý do FT trả việc và lý do CD không duyệt để riêng; số giây lấy từ server, không tính lại */
function Attempts({ row }: { row: HistoryRow }) {
  return (
    <ul className="timeline">
      {[...row.attempts]
        .sort((a, b) => a.assignmentNo - b.assignmentNo)
        .map((a) => (
          <li key={a.assignmentNo}>
            <b>Lượt {a.assignmentNo}</b>
            <span className="muted">
              {' '}
              · giao {formatTime(a.assignedAt)} · nhận {formatTime(a.acceptedAt)} · nộp {formatTime(a.completedAt)} · xử lý {formatDuration(a.processingSeconds)}
            </span>
            {a.rejectedAt && (
              <div>
                FT từ chối lúc {formatTime(a.rejectedAt)}: {a.rejectionReason ?? '—'}
              </div>
            )}
            {a.reworkedAt && (
              <div className="error">
                CD không duyệt lúc {formatTime(a.reworkedAt)}: {a.reworkReason ?? '—'}
              </div>
            )}
          </li>
        ))}
    </ul>
  );
}
