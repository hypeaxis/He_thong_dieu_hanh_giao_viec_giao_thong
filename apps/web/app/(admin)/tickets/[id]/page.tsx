'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import {
  ApiError,
  SOURCE_LABEL,
  STATUS_LABEL,
  allowedActions,
  formatDue,
  formatTime,
  isOverdue,
  type EventAction,
  type Severity,
  type TicketEvent,
  type Wo,
  type WoDetail,
} from '@wo/shared';
import { CD_ACTION_LABEL, TicketActionDialog, type CdAction } from '@/components/TicketActionDialog';
import { linksNeedRenew } from '@/lib/image-links';
import { LoadState } from '@/lib/load-state';
import { useApiData, useSession } from '@/lib/session';

const EVENT_LABEL: Record<EventAction, string> = {
  CREATED: 'Tạo WO',
  ASSIGNED: 'Giao FT',
  CD_REJECTED: 'CD từ chối',
  FT_REJECTED: 'FT từ chối nhận',
  ACCEPTED: 'FT nhận việc',
  PAUSED: 'Tạm dừng',
  RESUMED: 'Tiếp tục',
  COMPLETED: 'Nộp kết quả',
  REASSIGNED: 'Không duyệt, giao lại',
  APPROVED: 'Duyệt đóng',
};

// Quy đổi theo câu #13: nghiêm trọng, cao, trung bình, thấp
const SEVERITY_LABEL: Record<Severity, string> = { CRITICAL: 'Nghiêm trọng', MAJOR: 'Cao', MINOR: 'Trung bình', WARNING: 'Thấp' };

const REASON_LABEL: Record<string, string> = { SCHEDULE_FT_INACTIVE: 'FT trong lịch không còn hoạt động, chờ CD giao' };

export default function TicketDetailPage() {
  const { id } = useParams<{ id: string }>();
  const ticketId = Number(id);
  if (!/^\d+$/.test(id) || !Number.isSafeInteger(ticketId)) return <p className="error">Mã WO không hợp lệ.</p>;
  return <TicketDetail key={ticketId} ticketId={ticketId} />;
}

function TicketDetail({ ticketId }: { ticketId: number }) {
  const { user } = useSession();
  const { data, error, reload } = useApiData((api, signal) => api.getTicket(ticketId, { signal }), [ticketId], 5000);
  // snap: bản đang xem; seen: phiên bản người dùng đã chấp nhận xem. Bản mới hơn chỉ hiện khi bấm "Xem bản mới" (file 07 W03)
  const [snap, setSnap] = useState<WoDetail>();
  const [seen, setSeen] = useState<number>();
  const [action, setAction] = useState<CdAction | null>(null);
  const [notice, setNotice] = useState('');
  // Cùng version thì chỉ khác link ảnh (backend ký link mới mỗi lần T03): chỉ lấy bản mới khi ảnh lỗi hoặc link sắp hết hạn,
  // nếu không trình duyệt tải lại mọi ảnh sau mỗi 5 giây (W03: làm mới link hết hạn một lần)
  const [wantFresh, setWantFresh] = useState(false);
  const retried = useRef(new Set<string>());
  // Next giữ trạng thái trang đã rời (Activity ẩn): lúc rời thì đóng hộp thoại và bỏ phiên bản đã xem, quay lại thấy bản mới nhất
  useEffect(
    () => () => {
      setSeen(undefined);
      setAction(null);
      setNotice('');
    },
    [],
  );
  if (data && data !== snap && data.version <= (seen ?? data.version) && (data.version !== snap?.version || wantFresh || linksNeedRenew(snap, data))) {
    setSnap(data);
    setWantFresh(false);
    if (seen === undefined) setSeen(data.version);
  }
  const refreshImages = () => {
    setWantFresh(true);
    reload();
  };
  // Ảnh lỗi chỉ tự thử lại một lần theo objectKey, MinIO hỏng thật thì không lặp
  const onImageError = (key: string) => {
    if (retried.current.has(key)) return;
    retried.current.add(key);
    refreshImages();
  };

  if (!snap) {
    // 404: WO không tồn tại (FT xem WO người khác cũng nhận 404, nhưng FT không vào được web)
    if (error instanceof ApiError && error.status === 404)
      return (
        <div className="stack">
          <h1>Chi tiết WO</h1>
          <p className="error" role="alert">
            Không tìm thấy WO này.
          </p>
          <Link href="/tickets">Về danh sách WO</Link>
        </div>
      );
    return <LoadState loading={!error} error={error} onRetry={reload} />;
  }

  const stale = !!data && data.version > snap.version;
  const adopt = () => data && setSeen(data.version);
  const actions = user?.role === 'CD' ? (allowedActions(snap.status, 'CD') as CdAction[]) : [];
  const done = (res: Pick<Wo, 'version' | 'status'>) => {
    setNotice(`Đã ${CD_ACTION_LABEL[action!].toLowerCase()}: WO chuyển sang ${STATUS_LABEL[res.status]}.`);
    setSeen(res.version);
    setAction(null);
    reload();
  };

  return (
    <div className="stack">
      <div className="page-head">
        <h1>
          {snap.woCode} <span className="badge">{STATUS_LABEL[snap.status]}</span>
        </h1>
        <Link href="/tickets">Về danh sách</Link>
      </div>
      {stale && (
        <p className="card error" role="status">
          WO vừa thay đổi (phiên bản {snap.version} → {data!.version}). Màn hình đang giữ bản cũ.{' '}
          <button className="link" onClick={adopt}>
            Xem bản mới
          </button>
        </p>
      )}
      {notice && !stale && (
        <p className="card" role="status">
          {notice}
        </p>
      )}
      {!!error && <p className="muted">Chưa làm mới được, đang hiện dữ liệu lần trước. Hệ thống tự thử lại sau 5 giây.</p>}

      <div className="detail">
        <div className="stack">
          <Info wo={snap} />
          <Evidences wo={snap} refresh={refreshImages} onImageError={onImageError} />
          <Alarms wo={snap} />
        </div>
        <div className="stack">
          {user?.role === 'CD' && (
            <section className="card stack">
              <h2>Xử lý</h2>
              {actions.length ? (
                <div className="actions wrap">
                  {actions.map((a) => (
                    <button key={a} className={a === 'reject' || a === 'approve_not_ok' ? 'secondary' : undefined} disabled={stale} onClick={() => setAction(a)}>
                      {CD_ACTION_LABEL[a]}
                    </button>
                  ))}
                </div>
              ) : (
                <p className="muted">Không có thao tác cho CD ở trạng thái {STATUS_LABEL[snap.status]}.</p>
              )}
              {stale && <p className="muted">Xem bản mới trước khi thao tác.</p>}
            </section>
          )}
          <Timeline wo={snap} />
        </div>
      </div>

      {action && (
        <TicketActionDialog wo={snap} action={action} stale={stale} onAdopt={adopt} onDone={done} onClose={() => setAction(null)} reload={reload} />
      )}
    </div>
  );
}

function Info({ wo }: { wo: WoDetail }) {
  const rows: [string, React.ReactNode][] = [
    ['Tiêu đề', wo.title],
    ['Nguồn', SOURCE_LABEL[wo.source] + (wo.source === 'SCHEDULED' && !wo.scheduledAt ? ' (chạy ngay)' : '')],
    ...(wo.externalTicketId ? [['Mã bên nguồn', `${wo.sourceSystem ?? ''} ${wo.externalTicketId}`.trim()] as [string, string]] : []),
    ['Ưu tiên', wo.priority],
    ['FT', wo.ftName ?? (wo.ftUserId ? `Mã ${wo.ftUserId}` : 'Chưa giao')],
    ['Lượt giao', wo.assignmentNo],
    ['Hạn xử lý', <span key="due" className={isOverdue(wo) ? 'error' : undefined}>{formatDue(wo.dueAt) + (isOverdue(wo) ? ' (quá hạn)' : '')}</span>],
    ['Đối tượng', wo.targetObject ?? '—'],
    ['Mô tả', wo.description ?? '—'],
    ['Tạo lúc', formatTime(wo.createdAt)],
    ...(wo.closedAt ? [['Đóng lúc', formatTime(wo.closedAt)] as [string, string]] : []),
    ['Phiên bản', wo.version],
  ];
  return (
    <section className="card">
      <h2>Thông tin</h2>
      <dl className="info">
        {rows.map(([k, v]) => (
          <div key={k}>
            <dt>{k}</dt>
            <dd>{v}</dd>
          </div>
        ))}
      </dl>
    </section>
  );
}

/** Bằng chứng mới nhất trước; lý do không duyệt nằm đúng lượt của nó, không dùng lastReworkReason */
function Evidences({ wo, refresh, onImageError }: { wo: WoDetail; refresh: () => void; onImageError: (objectKey: string) => void }) {
  const list = [...wo.evidences].sort((a, b) => b.submittedAt.localeCompare(a.submittedAt));
  return (
    <section className="card stack">
      <h2>Bằng chứng</h2>
      {list.length === 0 && <p className="muted">Chưa có bằng chứng.</p>}
      {list.map((e) => (
        <article key={`${e.assignmentNo}-${e.submittedAt}`} className="evidence">
          <p className="muted">
            Lượt {e.assignmentNo} · {who(wo, e.submittedBy)} · {formatTime(e.submittedAt)}
          </p>
          {e.description && <p>{e.description}</p>}
          {e.images.length > 0 && (
            <div className="thumbs">
              {e.images.map((img, i) =>
                img.getUrl ? (
                  <a key={img.objectKey} href={img.getUrl} target="_blank" rel="noreferrer">
                    {/* eslint-disable-next-line @next/next/no-img-element -- link MinIO ký sẵn, không qua tối ưu ảnh của Next */}
                    <img src={img.getUrl} alt={`Ảnh ${i + 1}, lượt ${e.assignmentNo}`} onError={() => onImageError(img.objectKey)} />
                  </a>
                ) : (
                  <span key={img.objectKey} className="error">
                    Ảnh {i + 1} chưa tải được ({img.errorCode ?? 'không có link'}).{' '}
                    <button className="link" onClick={refresh}>
                      Thử lại
                    </button>
                  </span>
                ),
              )}
            </div>
          )}
          {e.reworkReason && (
            <p className="error">
              Không duyệt{e.reworkedAt ? ` lúc ${formatTime(e.reworkedAt)}` : ''}: {e.reworkReason}
            </p>
          )}
        </article>
      ))}
    </section>
  );
}

/** Cảnh báo giữ thứ tự receivedAt tăng dần như phản hồi */
function Alarms({ wo }: { wo: WoDetail }) {
  if (wo.alarms.length === 0) return null;
  return (
    <section className="card">
      <h2>Cảnh báo ({wo.alarms.length})</h2>
      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Nhận lúc</th>
              <th>Mã cảnh báo</th>
              <th>Mức</th>
              <th>Đối tượng</th>
              <th>Mã alarm nguồn</th>
            </tr>
          </thead>
          <tbody>
            {wo.alarms.map((a) => (
              <tr key={a.externalAlarmId}>
                <td>{formatTime(a.receivedAt)}</td>
                <td>{a.alarmCode}</td>
                <td>{SEVERITY_LABEL[a.severity]}</td>
                <td>{a.targetObject}</td>
                <td>{a.externalAlarmId}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}

/** Lịch sử theo woVersion tăng dần */
function Timeline({ wo }: { wo: WoDetail }) {
  const list = [...wo.events].sort((a, b) => a.woVersion - b.woVersion || a.id - b.id);
  return (
    <section className="card">
      <h2>Lịch sử</h2>
      <ol className="timeline">
        {list.map((ev) => (
          <li key={ev.id}>
            <b>{EVENT_LABEL[ev.action]}</b>
            {ev.ftUserId && (ev.action === 'ASSIGNED' || ev.action === 'REASSIGNED') ? ` → ${who(wo, ev.ftUserId)}` : ''}
            <span className="muted">
              {' '}
              · {actor(ev)} · {formatTime(ev.createdAt)} · v{ev.woVersion}
            </span>
            <div className="muted">
              {ev.fromStatus ? `${STATUS_LABEL[ev.fromStatus]} → ` : ''}
              {STATUS_LABEL[ev.toStatus]}
            </div>
            {ev.reason && <div>Lý do: {REASON_LABEL[ev.reason] ?? ev.reason}</div>}
          </li>
        ))}
      </ol>
    </section>
  );
}

const actor = (ev: TicketEvent) =>
  ev.actorName ?? (ev.actorType === 'SYSTEM' ? 'Hệ thống' : ev.actorType === 'SOURCE' ? 'Hệ thống nguồn' : `${ev.actorType} mã ${ev.actorId ?? '?'}`);

// Tên lấy từ FT hiện tại hoặc từ sự kiện người đó tự làm; không có thì hiện mã
function who(wo: WoDetail, userId: number) {
  if (userId === wo.ftUserId && wo.ftName) return wo.ftName;
  return wo.events.find((e) => e.actorId === userId && e.actorName)?.actorName ?? `FT mã ${userId}`;
}
