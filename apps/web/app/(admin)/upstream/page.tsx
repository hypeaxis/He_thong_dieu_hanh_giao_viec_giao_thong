'use client';

import { useRef, useState, type FormEvent } from 'react';
import Link from 'next/link';
import { SEVERITY_LABEL, SEVERITY_PRIORITY, STATUS_LABEL, type AlarmRequest, type Severity, type Wo } from '@wo/shared';
import { Field } from '@/components/Field';
import { isUnknownResult, serverErrors } from '@/lib/form-errors';
import { useSession } from '@/lib/session';
import { uuidV4 } from '@/lib/uuid';

type Key = keyof AlarmRequest;
type Errors = Partial<Record<Key | 'form', string>>;

const SEVERITIES = Object.keys(SEVERITY_LABEL) as Severity[];
/** Giới hạn theo hợp đồng N01 (04 mục 5); server vẫn kiểm lại */
const MAX: Record<Exclude<Key, 'severity'>, number> = { sourceSystem: 40, externalTicketId: 128, externalAlarmId: 128, alarmCode: 80, targetObject: 160, title: 200 };
const newIds = () => ({ externalTicketId: uuidV4(), externalAlarmId: uuidV4() });

export default function UpstreamPage() {
  // Chỉ dựng khi đã có phiên: mã ngẫu nhiên không được sinh lúc Next dựng trước trang
  const { user } = useSession();
  return user ? <AlarmSimulator /> : null;
}

/** W04: hai mã nguồn sinh một lần cho một ý định; gửi lại sau lỗi mạng giữ nguyên cả hai */
function AlarmSimulator() {
  const { api } = useSession();
  const [f, setF] = useState<AlarmRequest>(() => ({ sourceSystem: 'GNOC', alarmCode: '', targetObject: '', severity: 'MAJOR', title: '', ...newIds() }));
  const [ownTitle, setOwnTitle] = useState(false); // đã tự sửa tiêu đề thì không sinh đè nữa
  const [tried, setTried] = useState(false); // cặp mã đang hiện đã gửi: lần bấm sau là gửi lại
  const [sameTicket, setSameTicket] = useState(false);
  const [errors, setErrors] = useState<Errors>({});
  const [result, setResult] = useState<{ wo: Wo; externalAlarmId: string }>();
  const [busy, setBusy] = useState(false);
  const sending = useRef(false);

  const title = ownTitle ? f.title : [f.alarmCode.trim(), f.targetObject.trim()].filter(Boolean).join(' - ').slice(0, MAX.title);
  const set = (patch: Partial<AlarmRequest>) => {
    setF((x) => ({ ...x, ...patch }));
    // Đổi nguồn hoặc mã là một bản tin khác, không còn là gửi lại
    if (patch.sourceSystem !== undefined || patch.externalTicketId !== undefined || patch.externalAlarmId !== undefined) setTried(false);
  };

  function next(ids: Partial<AlarmRequest>, same: boolean) {
    set(ids);
    setSameTicket(same);
    setResult(undefined);
    setErrors({});
  }

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (sending.current) return;
    const req: AlarmRequest = { ...f, title };
    const errs: Errors = {};
    for (const k of Object.keys(MAX) as (keyof typeof MAX)[]) {
      req[k] = req[k].trim();
      if (req[k].length < 1 || req[k].length > MAX[k]) errs[k] = `Nhập từ 1 đến ${MAX[k]} ký tự.`;
    }
    setErrors(errs);
    if (Object.keys(errs).length) return;
    sending.current = true;
    setBusy(true);
    try {
      setResult({ wo: await api.receiveAlarm(req), externalAlarmId: req.externalAlarmId });
      setTried(true);
    } catch (err) {
      setResult(undefined);
      if (isUnknownResult(err)) {
        setTried(true);
        setErrors({ form: 'Chưa rõ kết quả (mất kết nối hoặc máy chủ lỗi). Bấm Gửi lại: hai mã giữ nguyên nên không tạo thêm WO.' });
      } else setErrors(serverErrors(err, [...(Object.keys(MAX) as Key[]), 'severity']));
    } finally {
      sending.current = false;
      setBusy(false);
    }
  }

  const input = (k: keyof typeof MAX, label: string, placeholder?: string) => (
    <Field label={label} error={errors[k]}>
      {(aria) => <input value={k === 'title' ? title : f[k]} onChange={(e) => (k === 'title' && setOwnTitle(true), set({ [k]: e.target.value }))} maxLength={MAX[k]} placeholder={placeholder} {...aria} />}
    </Field>
  );

  return (
    <div className="stack">
      <h1>Mô phỏng hệ thống nguồn</h1>
      <form className="form card" onSubmit={submit} noValidate>
        <p className="muted" role="status">
          {tried
            ? 'Đã gửi hai mã này. Bấm Gửi lại thì giữ nguyên cả hai, máy chủ trả lại WO đã có chứ không tạo thêm.'
            : sameTicket
              ? 'Cảnh báo mới cho cùng ticket: giữ mã ticket, mã cảnh báo mới.'
              : 'Sự cố mới: mã ticket và mã cảnh báo đều mới.'}
        </p>
        <div className="row">
          {input('sourceSystem', 'Hệ thống nguồn (bắt buộc)', 'GNOC, NOCPRO, QLCTKT…')}
          <Field label="Mức độ (bắt buộc)" error={errors.severity}>
            {(aria) => (
              <select value={f.severity} onChange={(e) => set({ severity: e.target.value as Severity })} {...aria}>
                {SEVERITIES.map((s) => (
                  <option key={s} value={s}>
                    {SEVERITY_LABEL[s]} ({s}) → {SEVERITY_PRIORITY[s]}
                  </option>
                ))}
              </select>
            )}
          </Field>
        </div>
        <div className="row">
          {input('alarmCode', 'Mã cảnh báo (bắt buộc)', 'Ví dụ POWER_FAIL')}
          {input('targetObject', 'Đối tượng (bắt buộc)', 'Ví dụ BTS_HN_01')}
        </div>
        {input('title', 'Tiêu đề (tự sinh, sửa được)')}
        {/* Mở sẵn khi mã sai, nếu không lỗi bị giấu trong mục đóng */}
        <details open={errors.externalTicketId || errors.externalAlarmId ? true : undefined}>
          <summary>Nâng cao: mã bên nguồn</summary>
          <div className="stack">
            {input('externalTicketId', 'Mã ticket bên nguồn')}
            {input('externalAlarmId', 'Mã cảnh báo bên nguồn')}
          </div>
        </details>
        {errors.form && (
          <p className="error" role="alert">
            {errors.form}
          </p>
        )}
        <div className="actions wrap">
          <button type="submit" disabled={busy}>
            {busy ? 'Đang gửi…' : tried ? 'Gửi lại' : sameTicket ? 'Gửi thêm cảnh báo' : 'Gửi cảnh báo'}
          </button>
          {tried && (
            <>
              <button type="button" className="secondary" disabled={busy} onClick={() => next({ externalAlarmId: uuidV4() }, true)}>
                Thêm cảnh báo cùng ticket
              </button>
              <button type="button" className="secondary" disabled={busy} onClick={() => next(newIds(), false)}>
                Sự cố mới
              </button>
            </>
          )}
        </div>
      </form>
      {result && (
        <section className="card" role="status">
          {/* Không suy ra đã thêm cảnh báo hay chưa: danh sách cảnh báo nằm ở chi tiết WO */}
          <h2>Máy chủ đã trả về WO</h2>
          <dl className="info">
            {[
              ['Mã WO', result.wo.woCode],
              ['Trạng thái', STATUS_LABEL[result.wo.status]],
              ['Ưu tiên', result.wo.priority],
              ['Phiên bản', result.wo.version],
              ['Mã ticket nguồn', `${result.wo.sourceSystem} ${result.wo.externalTicketId}`],
              ['Mã cảnh báo đã gửi', result.externalAlarmId],
            ].map(([k, v]) => (
              <div key={k}>
                <dt>{k}</dt>
                <dd>{v}</dd>
              </div>
            ))}
          </dl>
          <p>
            <Link className="button" href={`/tickets/${result.wo.ticketId}`}>
              Mở chi tiết WO
            </Link>
          </p>
        </section>
      )}
    </div>
  );
}
