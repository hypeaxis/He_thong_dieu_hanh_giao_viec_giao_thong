'use client';

import { useState } from 'react';
import Link from 'next/link';
import { ApiError, formatTime, type Device, type TestPushResult } from '@wo/shared';
import { NewUserForm } from '@/components/NewUserForm';
import { LoadState } from '@/lib/load-state';
import { useApiData, useSession } from '@/lib/session';

// W06: A03 liệt kê CD và FT, A04 thêm người, A06 theo User.id, A07/A08 theo Device.id (số), không dùng deviceId.

/** 202 không có nghĩa máy đã nhận: chỉ báo đã ghi mô phỏng hoặc đã xếp hàng (W06) */
const RESULT_TEXT: Record<TestPushResult['result'], string> = {
  RECORDED: 'Đã ghi mô phỏng',
  QUEUED: 'Đã xếp hàng',
};

type RowNote = { ok: boolean; text: string };

export default function UsersPage() {
  const { api } = useSession();
  // shortcut: lấy một trang 100 người, mỗi FT một lần A06; demo có vài người, khi đông người thì thêm phân trang
  const { data, error, loading, reload } = useApiData(
    async (api, signal) => {
      const people = await api.listUsers({ size: 100 }, { signal });
      // Chỉ FT có máy: CD dùng web, không đăng ký thiết bị
      return Promise.all(people.items.map(async (u) => ({ user: u, devices: u.role === 'FT' ? (await api.listDevices(u.id, { size: 20 }, { signal })).items : [] })));
    },
    [],
    5000,
  );
  // Kết quả từng dòng máy giữ qua các lần tự làm mới
  const [notes, setNotes] = useState<Record<number, RowNote>>({});
  const [busy, setBusy] = useState<number | null>(null);
  const [adding, setAdding] = useState(false);
  const [added, setAdded] = useState('');

  const errText = (e: unknown) => (e instanceof ApiError ? e.body.message : 'Không kết nối được máy chủ.');

  async function run(d: Device, act: 'test' | 'remove') {
    if (busy !== null) return;
    if (act === 'remove' && !window.confirm(`Gỡ máy "${d.deviceName}"? Máy sẽ ngừng nhận thông báo tới khi FT đăng nhập lại trên app.`)) return;
    setBusy(d.id);
    try {
      if (act === 'test') {
        const r = await api.testPush(d.id);
        setNotes((n) => ({ ...n, [d.id]: { ok: true, text: `${RESULT_TEXT[r.result]} (${r.mode})` } }));
      } else {
        await api.removeDevice(d.id);
        setNotes((n) => ({ ...n, [d.id]: { ok: true, text: 'Đã gỡ máy' } }));
        reload();
      }
    } catch (e) {
      setNotes((n) => ({ ...n, [d.id]: { ok: false, text: errText(e) } }));
    } finally {
      setBusy(null);
    }
  }

  return (
    <>
      <div className="page-head">
        <h1>Nhân viên và thiết bị</h1>
        {!adding && <button onClick={() => (setAdding(true), setAdded(''))}>Thêm nhân viên</button>}
      </div>
      {adding && (
        <NewUserForm
          reload={reload}
          onCancel={() => setAdding(false)}
          onDone={(u) => {
            setAdding(false);
            setAdded(`Đã thêm ${u.role} ${u.fullName} (${u.username}).${u.role === 'FT' ? ' Máy sẽ hiện sau khi FT đăng nhập app.' : ''}`);
            reload();
          }}
        />
      )}
      {added && (
        <p className="card" role="status">
          {added}
        </p>
      )}
      <p className="muted">
        Mỗi FT nên có đúng một máy đang hoạt động. Gửi thử chỉ kiểm tra đường gửi tới máy, tách khỏi thông báo nghiệp vụ. Tự làm mới mỗi 5 giây.
      </p>
      <LoadState loading={loading && !data} error={error} onRetry={reload} />
      {data && (
        <div className="table-wrap">
          <table className="devices">
            <thead>
              <tr>
                <th>Nhân viên</th>
                <th>Máy</th>
                <th>Trạng thái</th>
                <th>Hoạt động cuối</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {data.length === 0 && (
                <tr>
                  <td colSpan={5} className="muted">
                    Chưa có nhân viên nào.
                  </td>
                </tr>
              )}
              {data.flatMap(({ user: u, devices }) => {
                const who = (
                  <>
                    <strong>{u.fullName}</strong> <span className="badge off">{u.role}</span>
                    <div className="muted">
                      {u.username}
                      {!u.isActive && ' · ngừng hoạt động'}
                    </div>
                    {u.role === 'FT' && (
                      <Link className="textlink" href={`/users/${u.id}/history`}>
                        Lịch sử làm việc
                      </Link>
                    )}
                  </>
                );
                if (devices.length === 0)
                  return [
                    <tr key={`u${u.id}`}>
                      <td>{who}</td>
                      <td colSpan={4} className="muted">
                        {u.role === 'FT' ? 'Chưa có máy. FT đăng nhập app thì máy tự đăng ký.' : 'CD dùng web, không đăng ký máy.'}
                      </td>
                    </tr>,
                  ];
                return devices.map((d, i) => {
                  const note = notes[d.id];
                  const usable = d.isActive && d.hasPushToken;
                  return (
                    <tr key={`d${d.id}`}>
                      {i === 0 && <td rowSpan={devices.length}>{who}</td>}
                      <td className="wrap">
                        {d.deviceName}
                        <div className="muted">
                          {d.platform} · {d.deviceId}
                        </div>
                      </td>
                      <td>
                        <span className={d.isActive ? 'badge' : 'badge off'}>{d.isActive ? 'Đang hoạt động' : 'Đã gỡ'}</span>
                        <div className="muted">{d.hasPushToken ? 'Có token' : 'Chưa có token'}</div>
                      </td>
                      <td className="wrap">{d.lastSeenAt ? formatTime(d.lastSeenAt) : '-'}</td>
                      <td>
                        <div className="actions">
                          <button
                            className="secondary"
                            disabled={!usable || busy !== null}
                            title={usable ? undefined : 'Máy đã gỡ hoặc chưa có token nhận thông báo'}
                            onClick={() => run(d, 'test')}
                          >
                            {busy === d.id ? 'Đang gửi…' : 'Gửi thử'}
                          </button>
                          {d.isActive && (
                            <button className="secondary" disabled={busy !== null} onClick={() => run(d, 'remove')}>
                              Gỡ máy
                            </button>
                          )}
                        </div>
                        {note && (
                          <div role="status" className={note.ok ? 'muted' : 'error'}>
                            {note.text}
                          </div>
                        )}
                      </td>
                    </tr>
                  );
                });
              })}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}
