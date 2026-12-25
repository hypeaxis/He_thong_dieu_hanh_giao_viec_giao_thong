// Mục 3 kế hoạch web: hộp thoại qua các lần tự làm mới, gửi lại cùng khóa, Dashboard mở đúng bộ lọc,
// phiên theo vai trò, lịch sử FT nhiều lượt. Transport là dữ liệu mẫu, có thể chặn để giả lỗi mạng.
import { useEffect, type ReactNode } from 'react';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { Transport } from '@wo/shared';

const h = vi.hoisted(() => ({
  transport: undefined as unknown as Transport,
  path: '/',
  query: '',
  params: {} as Record<string, string>,
  router: { push: vi.fn(), replace: vi.fn() },
}));
vi.mock('next/navigation', () => ({
  useRouter: () => h.router,
  usePathname: () => h.path,
  useParams: () => h.params,
  useSearchParams: () => new URLSearchParams(h.query),
}));
vi.mock('@wo/shared', async (load) => ({ ...(await load<typeof import('@wo/shared')>()), createFixtureTransport: () => (req: Parameters<Transport>[0]) => h.transport(req) }));

const { createFixtureTransport: fixture } = await vi.importActual<typeof import('@wo/shared')>('@wo/shared');
const { FIXTURE_PASSWORD } = await import('@wo/shared');
const { SessionProvider, useSession } = await import('@/lib/session');
const { readFilter } = await import('@/lib/ticket-filter');
const { default: AdminLayout } = await import('@/app/(admin)/layout');
const { default: Dashboard } = await import('@/app/(admin)/dashboard/page');
const { default: Detail } = await import('@/app/(admin)/tickets/[id]/page');
const { default: Tickets } = await import('@/app/(admin)/tickets/page');
const { default: NewTicket } = await import('@/app/(admin)/tickets/new/page');
const { default: Upstream } = await import('@/app/(admin)/upstream/page');
const { default: Schedules } = await import('@/app/(admin)/schedules/page');
const { default: Users } = await import('@/app/(admin)/users/page');
const { default: History } = await import('@/app/(admin)/users/[id]/history/page');
const { default: Login } = await import('@/app/login/page');

let session: ReturnType<typeof useSession>;
function Probe() {
  const s = useSession();
  useEffect(() => {
    session = s;
  });
  return null;
}
async function open(username: string | null, ui: ReactNode) {
  render(
    <SessionProvider>
      <Probe />
      {ui}
    </SessionProvider>,
  );
  if (username) await act(() => session.login(username, FIXTURE_PASSWORD));
}
const poll = (n = 1) => act(() => vi.advanceTimersByTimeAsync(5100 * n));
const type = (label: RegExp, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });
const press = (name: string | RegExp, root: { getByRole: typeof screen.getByRole } = screen) => act(async () => void fireEvent.click(root.getByRole('button', { name })));
/** Ghi lại request theo đường dẫn; block trả true thì coi như mất mạng */
function spy(block: (path: string, n: number) => boolean = () => false, afterServer = false) {
  const real = fixture();
  const seen: Parameters<Transport>[0][] = [];
  h.transport = async (req) => {
    seen.push(req);
    const drop = block(req.path, seen.filter((r) => r.path === req.path).length);
    if (drop && !afterServer) throw new TypeError('mất mạng');
    const res = await real(req);
    if (drop) throw new TypeError('mất phản hồi');
    return res;
  };
  return { real, sent: (path: string) => seen.filter((r) => r.path === path) };
}

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  h.transport = fixture();
  Object.assign(h, { path: '/', query: '', params: {} });
  h.router.push.mockReset();
  h.router.replace.mockReset();
  // jsdom chưa có showModal/close
  HTMLDialogElement.prototype.showModal = function () {
    this.open = true;
  };
  HTMLDialogElement.prototype.close = function () {
    this.open = false;
    this.dispatchEvent(new Event('close'));
  };
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

test('hộp thoại giữ nội dung qua hai lần tự làm mới; WO đổi thì chặn gửi tới khi xem bản mới', async () => {
  const net = spy();
  h.params = { id: '101' };
  await open('cd.demo', <Detail />);
  await screen.findByRole('heading', { name: /WO-000101/ });
  await press('Từ chối');
  type(/Lý do/, 'Trùng việc');
  await poll(2);
  expect(screen.getByLabelText(/Lý do/)).toHaveProperty('value', 'Trùng việc');

  await act(() => session.api.receiveAlarm({ sourceSystem: 'GNOC', externalTicketId: 'TK001', externalAlarmId: 'moi', alarmCode: 'X', targetObject: 'Y', severity: 'CRITICAL', title: 'Z' }));
  await poll();
  const dialog = within(screen.getByRole('dialog'));
  const send = dialog.getByRole('button', { name: 'Từ chối' }) as HTMLButtonElement;
  expect(send.disabled).toBe(true);
  fireEvent.submit(send.form!);
  expect(net.sent('/tickets/101/reject')).toHaveLength(0);

  await press('Xem bản mới', dialog);
  expect(screen.getByLabelText(/Lý do/)).toHaveProperty('value', 'Trùng việc');
  await press('Từ chối', dialog);
  await waitFor(() => expect(net.sent('/tickets/101/reject')).toHaveLength(1));
  expect(net.sent('/tickets/101/reject')[0].body).toEqual({ expectedVersion: 2, reason: 'Trùng việc' });
});

test('ô chọn FT tự tải lại sau khi mất mạng, lý do đang gõ còn nguyên', async () => {
  let down = true;
  spy((p) => down && p.startsWith('/users'));
  h.params = { id: '105' };
  await open('cd.demo', <Detail />);
  await screen.findByRole('heading', { name: /WO-000105/ });
  await press('Không duyệt');
  type(/Lý do/, 'Thiếu ảnh');
  await screen.findByText(/Không tải được danh sách FT/);
  down = false;
  await poll();
  await screen.findByRole('option', { name: /FT B/ });
  expect(screen.getByLabelText(/Lý do/)).toHaveProperty('value', 'Thiếu ảnh');
});

test('tạo WO: mất phản hồi rồi gửi lại dùng cùng khóa, chỉ có một WO', async () => {
  const net = spy((p, n) => p === '/tickets' && n === 1, true);
  await open('cd.demo', <NewTicket />);
  type(/Tiêu đề/, 'Kiểm tra trạm thử');
  type(/Ưu tiên/, 'P2');
  type(/Hạn xử lý/, '2099-01-01T08:00');
  await press('Tạo WO');
  await screen.findByText(/Chưa rõ kết quả/);
  await press('Tạo WO');
  await waitFor(() => expect(h.router.replace).toHaveBeenCalled());
  const [a, b] = net.sent('/tickets').map((r) => r.headers['Idempotency-Key']);
  expect(a).toMatch(/^[0-9a-f-]{36}$/);
  expect(b).toBe(a);
  expect((await session.api.listTickets({ size: 100 })).items.filter((w) => w.title === 'Kiểm tra trạm thử')).toHaveLength(1);
});

test('mọi ô Dashboard mở danh sách có đúng số WO ghi trên ô', async () => {
  await open('admin.demo', <Dashboard />);
  const cards = await screen.findAllByRole('link');
  expect(cards.length).toBeGreaterThan(10);
  for (const card of cards) {
    const query = new URL((card as HTMLAnchorElement).href).searchParams;
    const { total } = await session.api.listTickets(readFilter(query));
    expect(card.querySelector('b')!.textContent, card.textContent!).toBe(String(total));
  }
});

test('phiên theo vai trò: menu, trang bị chặn, FT không vào được web', async () => {
  h.path = '/schedules';
  await open('cd.demo', <AdminLayout>nội dung</AdminLayout>);
  expect(screen.getByText(/không có quyền xem trang này/)).toBeTruthy();
  expect(screen.queryByRole('link', { name: 'Việc định kỳ' })).toBeNull();
  expect(screen.getByRole('link', { name: 'Mô phỏng nguồn' })).toBeTruthy();
  await act(() => session.login('admin.demo', FIXTURE_PASSWORD));
  expect(screen.queryByText(/không có quyền xem trang này/)).toBeNull();
  expect(screen.getByRole('link', { name: 'Việc định kỳ' })).toBeTruthy();
  await act(async () => session.logout());
  await act(() => session.login('ft.a', FIXTURE_PASSWORD));
  expect(session.user).toBeNull();
});

test('đăng xuất không chờ máy chủ; hết phiên thì màn đăng nhập nói lý do', async () => {
  const real = fixture();
  h.transport = (req) => (req.path === '/auth/logout' ? new Promise(() => {}) : real(req));
  await open('cd.demo', <Login />);
  await act(async () => session.logout());
  expect(session.user).toBeNull();
  expect(screen.queryByText(/Phiên đã hết hạn/)).toBeNull();

  await act(() => session.login('cd.demo', FIXTURE_PASSWORD));
  h.transport = async () => ({ status: 401, body: { code: 'UNAUTHENTICATED', message: 'Hết hạn', fieldErrors: [], currentVersion: null, traceId: 't' } }) as never;
  await act(() => session.api.getSummary().then(undefined, () => undefined));
  expect(session.user).toBeNull();
  expect(screen.getByText(/Phiên đã hết hạn/)).toBeTruthy();
});

test('lịch sử FT: mở được từng lượt của WO bị trả, tách lý do của FT và của CD', async () => {
  h.params = { id: '32' };
  await open('admin.demo', <History />);
  const row = (await screen.findByRole('link', { name: 'WO-000205' })).closest('tr')!;
  await press(/Xem 2 lượt/, within(row));
  const attempts = screen.getAllByRole('listitem');
  expect(attempts).toHaveLength(2);
  expect(attempts[0].textContent).toMatch(/Lượt 2.*xử lý 00:10:00.*CD không duyệt.*Cần ảnh mới/);
  expect(attempts[1].textContent).toMatch(/Lượt 3.*xử lý 00:07:00/);
  expect(attempts[1].textContent).not.toMatch(/không duyệt/);
});

test('mô phỏng nguồn: gửi lại giữ hai mã, thêm cảnh báo cùng ticket chỉ đổi mã cảnh báo, sự cố mới đổi cả hai', async () => {
  const net = spy((p, n) => p === '/alarms' && n === 1, true);
  await open('cd.demo', <Upstream />);
  type(/^Mã cảnh báo \(/, 'POWER_FAIL');
  type(/Đối tượng/, 'BTS_HN_99');
  await press('Gửi cảnh báo');
  await screen.findByText(/Chưa rõ kết quả/);
  await press('Gửi lại');
  await screen.findByRole('link', { name: 'Mở chi tiết WO' });
  await press('Thêm cảnh báo cùng ticket');
  await press('Gửi thêm cảnh báo');
  await screen.findByRole('link', { name: 'Mở chi tiết WO' });
  await press('Sự cố mới');
  await press('Gửi cảnh báo');
  await waitFor(() => expect(net.sent('/alarms')).toHaveLength(4));
  const ids = net.sent('/alarms').map((r) => r.body as { externalTicketId: string; externalAlarmId: string; title: string });
  expect(ids[0].title).toBe('POWER_FAIL - BTS_HN_99');
  expect(ids[1]).toEqual(ids[0]);
  expect(ids[2].externalTicketId).toBe(ids[0].externalTicketId);
  expect(ids[2].externalAlarmId).not.toBe(ids[0].externalAlarmId);
  expect(ids[3].externalTicketId).not.toBe(ids[0].externalTicketId);
});

test('sửa lịch: chỉ gửi trường đổi; lịch đổi trên máy chủ thì phải xem bản mới, ô đã sửa còn nguyên', async () => {
  const net = spy();
  await open('admin.demo', <Schedules />);
  await screen.findByText('Kiểm tra nguồn BTS');
  await press('Sửa');
  await screen.findByRole('option', { name: /FT B/ });
  type(/Tên việc/, 'Đo nguồn BTS');
  await act(() => session.api.patchSchedule(7, { expectedVersion: 1, durationMinutes: 90 }));
  await poll();
  const dialog = within(screen.getByRole('dialog'));
  expect(dialog.getByRole('button', { name: 'Lưu' })).toHaveProperty('disabled', true);
  await press('Xem bản mới', dialog);
  expect(dialog.getByLabelText(/Tên việc/)).toHaveProperty('value', 'Đo nguồn BTS');
  expect(dialog.getByLabelText(/Số phút/)).toHaveProperty('value', '90');
  await press('Lưu', dialog);
  await waitFor(() => expect(net.sent('/schedules/7')).toHaveLength(2));
  expect(net.sent('/schedules/7')[1].body).toEqual({ expectedVersion: 2, title: 'Đo nguồn BTS' });
});

test('Chạy ngay: mất phản hồi rồi bấm lại dùng cùng khóa', async () => {
  const net = spy((p, n) => p === '/schedules/7/run-now' && n === 1, true);
  await open('admin.demo', <Schedules />);
  await screen.findByText('Kiểm tra nguồn BTS');
  await press('Chạy ngay');
  await screen.findByText(/Chưa rõ kết quả/);
  await press('Chạy ngay');
  await waitFor(() => expect(h.router.push).toHaveBeenCalledWith(expect.stringMatching(/^\/tickets\/\d+$/)));
  const keys = net.sent('/schedules/7/run-now').map((r) => r.headers['Idempotency-Key']);
  expect(keys).toHaveLength(2);
  expect(keys[1]).toBe(keys[0]);
});

test('thêm nhân viên: tên trùng báo cạnh ô và giữ nội dung, sửa lại thì thêm được', async () => {
  await open('admin.demo', <Users />);
  await screen.findByText('FT A');
  await press('Thêm nhân viên');
  type(/Tên đăng nhập/, 'ft.a');
  type(/Họ tên/, 'FT C');
  type(/Mật khẩu/, FIXTURE_PASSWORD);
  await press('Thêm nhân viên');
  await waitFor(() => expect(screen.getByLabelText(/Tên đăng nhập/).getAttribute('aria-invalid')).toBe('true'));
  type(/Tên đăng nhập/, 'ft.c');
  await press('Thêm nhân viên');
  await screen.findByText(/Đã thêm FT FT C \(ft.c\)/);
});

test.each([
  ['duyệt WO', 'cd.demo', <Detail key="d" />, 'Duyệt đóng', 'Duyệt đóng', '/tickets/105/approve'],
  ['sửa lịch', 'admin.demo', <Schedules key="s" />, 'Sửa', 'Lưu', '/schedules/7'],
])('%s: đang gửi thì không đóng được hộp thoại, máy chủ từ chối thì thấy lý do', async (_, username, ui, openName, sendName, path) => {
  const real = fixture();
  let answer = () => {};
  h.transport = async (req) => {
    if (req.path !== path) return real(req);
    await new Promise<void>((r) => (answer = r));
    return { status: 422, body: { code: 'VALIDATION_ERROR', message: 'Máy chủ từ chối', fieldErrors: [], currentVersion: null, traceId: 't' } } as never;
  };
  h.params = { id: '105' };
  await open(username, ui);
  await screen.findByRole('button', { name: openName });
  await press(openName);
  const box = screen.getByRole('dialog');
  if (openName === 'Sửa') type(/Tên việc/, 'Tên mới');
  await press(sendName, within(box));
  // closedby="none": Esc không đóng. Chặn sự kiện cancel không đủ, Chrome vẫn đóng ở lần Esc thứ hai
  expect(box.getAttribute('closedby')).toBe('none');
  await press('Hủy', within(box));
  await act(async () => answer());
  expect(within(box).getByText('Máy chủ từ chối')).toBeTruthy();
  expect(box.getAttribute('closedby')).toBeNull();
  await press('Hủy', within(box));
  expect(screen.queryByRole('dialog')).toBeNull();
});

test('danh sách WO: size trên URL đi vào request, giữ khi chuyển trang và khi lọc, lọc mới về trang đầu', async () => {
  const { sent } = spy();
  Object.assign(h, { path: '/tickets', query: 'size=2&page=1' });
  await open('cd.demo', <Tickets />);
  const nav = await screen.findByRole('navigation', { name: 'Phân trang' });
  expect(sent('/tickets?page=1&size=2').length).toBeGreaterThan(0);
  expect(nav.textContent).toMatch(/Trang 2\//);
  await press('Trang sau', within(nav));
  expect(h.router.push).toHaveBeenLastCalledWith('/tickets?page=2&size=2');
  await press('Trang trước', within(nav));
  expect(h.router.push).toHaveBeenLastCalledWith('/tickets?size=2');
  type(/^Ưu tiên/, 'P2');
  expect(h.router.push).toHaveBeenLastCalledWith('/tickets?priority=P2&size=2');
});

test('bảng thiết bị hiện nền tảng của máy', async () => {
  await open('admin.demo', <Users />);
  expect(await screen.findByText('ANDROID · install-a')).toBeTruthy();
});

test('tạo WO: máy chủ báo lỗi ở trường không có trên form thì vẫn hiện ra', async () => {
  const real = h.transport;
  h.transport = async (req) =>
    req.path === '/tickets' && req.method === 'POST'
      ? ({ status: 422, body: { code: 'VALIDATION_ERROR', message: 'Sai', fieldErrors: [{ field: 'truongLa', message: 'Trường lạ sai' }], currentVersion: null, traceId: 't' } } as never)
      : real(req);
  await open('cd.demo', <NewTicket />);
  type(/Tiêu đề/, 'Thử');
  type(/Ưu tiên/, 'P2');
  type(/Hạn xử lý/, '2099-01-01T08:00');
  await press('Tạo WO');
  expect((await screen.findByRole('alert')).textContent).toBe('Trường lạ sai');
});
