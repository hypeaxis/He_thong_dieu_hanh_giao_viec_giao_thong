'use client';

import Link from 'next/link';
import { SOURCE_LABEL, STATUS_LABEL, toQuery, type Priority, type Source, type Status, type TicketFilter } from '@wo/shared';
import { LoadState } from '@/lib/load-state';
import { useApiData } from '@/lib/session';

function Card({ label, value, filter }: { label: string; value: number; filter: TicketFilter }) {
  return (
    <Link className="card stat" href={'/tickets' + toQuery(filter)}>
      <span className="muted">{label}</span>
      <b>{value}</b>
    </Link>
  );
}

export default function DashboardPage() {
  const { data, error, loading, reload } = useApiData((api, signal) => api.getSummary({ signal }), [], 5000);

  return (
    <>
      <h1>Dashboard</h1>
      <LoadState loading={loading && !data} error={error} onRetry={reload} />
      {data && (
        <div className="stack">
          <section className="grid">
            <Card label="Tổng số WO" value={data.total} filter={{}} />
            <Card label="Hàng chờ CD (Chờ CD + Chờ phê duyệt)" value={data.cdQueue} filter={{ status: ['WAITING_CD', 'PENDING_APPROVAL'] }} />
            <Card label="Quá hạn" value={data.overdue} filter={{ overdue: true }} />
          </section>
          <h2>Theo trạng thái</h2>
          <section className="grid">
            {(Object.keys(data.byStatus) as Status[]).map((s) => (
              <Card key={s} label={STATUS_LABEL[s]} value={data.byStatus[s]} filter={{ status: [s] }} />
            ))}
          </section>
          <h2>Theo ưu tiên</h2>
          <section className="grid">
            {(Object.keys(data.byPriority) as Priority[]).map((p) => (
              <Card key={p} label={p} value={data.byPriority[p]} filter={{ priority: p }} />
            ))}
          </section>
          <h2>Theo nguồn</h2>
          <section className="grid">
            {(Object.keys(data.bySource) as Source[]).map((s) => (
              <Card key={s} label={SOURCE_LABEL[s]} value={data.bySource[s]} filter={{ source: s }} />
            ))}
          </section>
        </div>
      )}
    </>
  );
}
