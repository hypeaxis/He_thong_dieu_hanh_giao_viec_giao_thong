import { PUSH_PROVIDER } from '../config';
import { mockPush } from '../push';

/** Bản MOCK: link wodemo://mock-push?... là thông báo giả (xem mockPush), không điều hướng */
export function redirectSystemPath({ path }: { path: string; initial: boolean }) {
  if (PUSH_PROVIDER === 'MOCK' && path.includes('mock-push')) {
    mockPush(path);
    return null;
  }
  return path;
}
