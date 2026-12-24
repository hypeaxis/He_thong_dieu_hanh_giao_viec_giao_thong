import { test } from 'node:test';
import assert from 'node:assert/strict';
import type { WoDetail } from '@wo/shared';
import { linksNeedRenew } from './image-links.ts';

const wo = (...expires: (string | null)[]) => ({ evidences: [{ images: expires.map((expiresAt) => ({ expiresAt })) }] }) as unknown as WoDetail;

test('đổi link ảnh khi link mới hết hạn muộn hơn từ 5 phút, không đổi mỗi lần tự làm mới', () => {
  const held = wo('2026-12-24T02:10:00Z');
  assert.equal(linksNeedRenew(held, wo('2026-12-24T02:10:05Z')), false);
  assert.equal(linksNeedRenew(held, wo('2026-12-24T02:14:59Z')), false);
  assert.equal(linksNeedRenew(held, wo('2026-12-24T02:15:00Z')), true);
  assert.equal(linksNeedRenew(wo(), wo()), false); // WO không có ảnh
  assert.equal(linksNeedRenew(held, wo(null)), false); // MinIO lỗi: giữ link đang có
});
