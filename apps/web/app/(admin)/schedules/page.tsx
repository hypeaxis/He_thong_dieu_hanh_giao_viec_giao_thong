'use client';

import { useRef, useState } from 'react';
import { useRouter } from 'next/navigation';
import { ApiError, formatTime, type Schedule } from '@wo/shared';
import { ScheduleDialog } from '@/components/ScheduleDialog';
import { isUnknownResult } from '@/lib/form-errors';
import { LoadState } from '@/lib/load-state';
import { useApiData, useSession } from '@/lib/session';
import { uuidV4 } from '@/lib/uuid';

const SIZE = 20;

/** W05: việc định kỳ, chỉ ADMIN. WO do bộ lập lịch ở backend sinh, web không tự hẹn giờ */
export default function SchedulesPage() {
  const { api } = useSession();
  const router = useRouter();
  const [page, setPage] = useState(0);
  const { data, error, loading, reload } = useApiData((api, signal) => api.listSchedules({ page, size: SIZE }, { signal }), [page], 5000);
  const [editing, setEditing] = useState<Schedule | 'new' | null>(null);
  const [notice, setNotice] = useState<{ ok: boolean; text: string }>();
  const [busy, setBusy] = useState<number | null>(null);
  // Chạy ngay: một khóa cho một ý định, giữ lại khi mất phản hồi để lần bấm sau không sinh thêm WO
  const runKeys = useRef(new Map<number, string>());

  async function run(s: Schedule, act: 'toggle' | 'run') {
    if (busy !== null) return;
    setBusy(s.id);
    setNotice(undefined);
    try {
      if (act === 'toggle') {
        await api.patchSchedule(s.id, { expectedVersion: s.version, isActive: !s.isActive });
        setNotice({ ok: true, text: `Đã ${s.isActive ? 'tắt' : 'bật'} lịch “${s.title}”.` });
        reload();
      } else {
        const key = runKeys.current.get(s.id) ?? uuidV4();
        runKeys.current.set(s.id, key);
        const wo = await api.runScheduleNow(s.id, key);
        runKeys.current.delete(s.id);
        // Vào hàng chờ CD (FT bị khóa) thì lý do nằm ở lịch sử của chi tiết WO
        router.push(`/tickets/${wo.ticketId}`);
      }
    } catch (e) {
      if (isUnknownResult(e)) {
        setNotice({ ok: false, text: act === 'run' ? 'Chưa rõ kết quả. Bấm Chạy ngay lần nữa, hệ thống không tạo trùng WO.' : 'Chưa rõ kết quả. Đang đọc lại danh sách, kiểm tra trước khi bấm lại.' });
      } else {
        runKeys.current.delete(s.id);
        setNotice({ ok: false, text: (e as ApiError).body.message });
      }
      reload();
    } finally {
      setBusy(null);
    }
  }

  const pages = data ? Math.max(1, Math.ceil(data.total / SIZE)) : 1;
  return (
    <>
      <div className="page-head">
        <h1>Việc định kỳ</h1>
        <button onClick={() => setEditing('new')}>Thêm lịch</button>
      </div>
      <p className="muted">Giờ chạy theo giờ Việt Nam. Hạn của WO bằng giờ tạo cộng số phút xử lý. Chạy ngay dùng được cả khi lịch tắt và không đổi lần chạy tới.</p>
      {notice && (
        <p className={notice.ok ? 'card' : 'card error'} role="status">
          {notice.text}
        </p>
      )}
      <LoadState loading={loading && !data} error={error} onRetry={reload} />
      {data && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Tên việc</th>
                <th>Ưu tiên</th>
                <th>FT nhận</th>
                <th>Số phút</th>
                <th>Lịch chạy (cron)</th>
                <th>Lần chạy tới</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {data.items.length === 0 && (
                <tr>
                  <td colSpan={7} className="muted">
                    Chưa có lịch nào.
                  </td>
                </tr>
              )}
              {data.items.map((s) => (
                <tr key={s.id}>
                  <td>{s.title}</td>
                  <td>{s.priority}</td>
                  <td>{s.ftName ?? `Mã ${s.ftUserId}`}</td>
                  <td>{s.durationMinutes}</td>
                  <td>
                    <code>{s.cronExpr}</code>
                  </td>
                  <td>{s.isActive ? formatTime(s.nextRunAt) : 'Đã tắt'}</td>
                  <td>
                    <div className="actions wrap">
                      <button className="secondary" disabled={busy !== null} onClick={() => run(s, 'run')}>
                        Chạy ngay
                      </button>
                      <button className="secondary" disabled={busy !== null} onClick={() => setEditing(s)}>
                        Sửa
                      </button>
                      <button className="secondary" disabled={busy !== null} onClick={() => run(s, 'toggle')}>
                        {s.isActive ? 'Tắt' : 'Bật'}
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {(pages > 1 || page > 0) && (
        <nav className="pager" aria-label="Phân trang">
          <button className="secondary" disabled={page === 0} onClick={() => setPage(Math.min(page, pages) - 1)}>
            Trang trước
          </button>
          <span>
            Trang {page + 1}/{pages}
          </span>
          <button className="secondary" disabled={page + 1 >= pages} onClick={() => setPage(page + 1)}>
            Trang sau
          </button>
        </nav>
      )}
      {editing && (
        <ScheduleDialog
          schedule={editing === 'new' ? undefined : editing}
          latest={editing === 'new' ? undefined : data?.items.find((x) => x.id === editing.id)}
          onDone={(text) => {
            setNotice({ ok: true, text });
            reload();
          }}
          onClose={() => setEditing(null)}
          reload={reload}
        />
      )}
    </>
  );
}
