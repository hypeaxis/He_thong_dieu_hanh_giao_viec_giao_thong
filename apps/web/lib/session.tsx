'use client';

import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { createApi, createFixtureTransport, fetchTransport, type Api, type Transport, type User } from '@wo/shared';

// NEXT_PUBLIC_DATA_MODE: FIXTURE (mặc định, dữ liệu mẫu trong trình duyệt) hoặc HTTP (backend thật, file 10)
const DATA_MODE = process.env.NEXT_PUBLIC_DATA_MODE === 'HTTP' ? 'HTTP' : 'FIXTURE';

// JWT chỉ nằm trong bộ nhớ của tab (W01): tải lại trang thì đăng nhập lại; mỗi tab là một phiên riêng.
// Mỗi tab có bộ nhớ JS riêng, nên token và client để ở phạm vi module.
let token: string | null = null;
let onExpired = () => {};
let base: Transport | undefined;

const api = createApi(async (req) => {
  // Tạo transport lúc gọi lần đầu (trong trình duyệt), không lúc prerender
  base ??= DATA_MODE === 'HTTP' ? fetchTransport(process.env.NEXT_PUBLIC_API_BASE_URL ?? 'http://localhost:8080') : createFixtureTransport();
  const res = await base(req);
  // 401 ngoài đăng nhập: bỏ phiên một lần, khung điều hướng đưa về /login
  if (res.status === 401 && token && req.headers.Authorization === 'Bearer ' + token) {
    token = null;
    onExpired();
  }
  return res;
}, () => token);

interface SessionValue {
  user: User | null;
  api: Api;
  dataMode: 'FIXTURE' | 'HTTP';
  /** Vừa bị đưa về đăng nhập vì phiên hết hạn (401), không phải tự đăng xuất */
  expired: boolean;
  /** Trả user; FT bị từ chối ở web, không giữ phiên */
  login: (username: string, password: string) => Promise<User>;
  logout: () => void;
}

const Ctx = createContext<SessionValue | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [expired, setExpired] = useState(false);
  useEffect(() => {
    onExpired = () => {
      setUser(null);
      setExpired(true);
    };
  }, []);

  const value = useMemo<SessionValue>(
    () => ({
      user,
      api,
      dataMode: DATA_MODE,
      expired,
      async login(username, password) {
        const res = await api.login({ username, password });
        if (res.user.role !== 'FT') {
          token = res.accessToken;
          setUser(res.user);
          setExpired(false);
        }
        return res.user;
      },
      logout() {
        // Web gửi {}: chỉ kết thúc phiên, không gỡ máy. Xóa phiên cục bộ ngay, không chờ: máy chủ treo thì dữ liệu không nằm lại trên màn hình
        void api.logout().catch(() => undefined);
        token = null;
        setUser(null);
      },
    }),
    [user, expired],
  );
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

export function useSession() {
  const v = useContext(Ctx);
  if (!v) throw new Error('useSession cần SessionProvider');
  return v;
}

/**
 * Đọc dữ liệu theo phiên hiện tại. Hủy request cũ khi đổi tham số, đổi người hoặc rời trang,
 * nên kết quả của phiên trước không ghi đè màn hình của phiên sau.
 * pollMs: hỏi lại định kỳ (các trang đang mở dùng 5 giây, file 07 W03).
 */
export function useApiData<T>(load: (api: Api, signal: AbortSignal) => Promise<T>, deps: unknown[], pollMs?: number) {
  const { user } = useSession();
  // Kết quả gắn với người + tham số đã tải; đổi bộ lọc hay đổi người thì không hiện số liệu cũ.
  // Thử lại (tick) giữ dữ liệu đang có để màn hình không chớp.
  const key = JSON.stringify([user?.id ?? null, ...deps]);
  const [state, setState] = useState<{ key?: string; data?: T; error?: unknown }>({});
  const [tick, setTick] = useState(0);
  useEffect(() => {
    if (!user) return;
    const ac = new AbortController();
    let timer: ReturnType<typeof setTimeout> | undefined;
    // Hẹn lần sau chỉ khi lần này xong, nên không chồng request. Tab ẩn thì bỏ lượt, hiện lại thì tải một lần.
    const reload = () => !document.hidden && setTick((t) => t + 1);
    const next = () => {
      if (pollMs && !ac.signal.aborted) timer = setTimeout(reload, pollMs);
    };
    load(api, ac.signal)
      .then(
        (data) => !ac.signal.aborted && setState({ key, data }),
        (error) => !ac.signal.aborted && setState((s) => ({ key, data: s.key === key ? s.data : undefined, error })),
      )
      .finally(next);
    if (pollMs) document.addEventListener('visibilitychange', reload);
    return () => {
      ac.abort();
      clearTimeout(timer);
      document.removeEventListener('visibilitychange', reload);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, tick]);
  const current = state.key === key ? state : {};
  return { data: current.data, error: current.error, loading: !current.data && !current.error, reload: () => setTick((t) => t + 1) };
}
