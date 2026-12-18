import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { createApi, createFixtureTransport, fetchTransport, type Transport, type User } from '@wo/shared';
import { API_BASE_URL, DATA_MODE } from './config';

// Một app chỉ có một phiên FT, nên token và client nằm ở phạm vi module.
// shortcut: M01 giữ JWT trong bộ nhớ; M02 chuyển sang expo-secure-store, kiểm hạn khi mở lại app,
// đăng ký thiết bị A05 kèm registrationSeq và A02 theo bindingId.
const base: Transport = DATA_MODE === 'HTTP' ? fetchTransport(API_BASE_URL) : createFixtureTransport();
let token: string | null = null;
let onExpired = () => {};

export const api = createApi(async (req) => {
  const res = await base(req);
  // 401 ngoài đăng nhập: bỏ phiên của đúng token đó, màn hình quay về đăng nhập
  if (res.status === 401 && token && req.headers.Authorization === 'Bearer ' + token) {
    token = null;
    onExpired();
  }
  return res;
}, () => token);

interface SessionValue {
  user: User | null;
  api: typeof api;
  /** Trả user; ADMIN/CD không giữ phiên trên app */
  login(username: string, password: string): Promise<User>;
  logout(): Promise<void>;
}

const Ctx = createContext<SessionValue | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  useEffect(() => {
    onExpired = () => setUser(null);
  }, []);

  const value = useMemo<SessionValue>(
    () => ({
      user,
      api,
      async login(username, password) {
        const res = await api.login({ username, password });
        if (res.user.role === 'FT') {
          token = res.accessToken;
          setUser(res.user);
        }
        return res.user;
      },
      async logout() {
        await api.logout().catch(() => undefined);
        token = null;
        setUser(null);
      },
    }),
    [user],
  );
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

export function useSession() {
  const v = useContext(Ctx);
  if (!v) throw new Error('useSession cần SessionProvider');
  return v;
}
