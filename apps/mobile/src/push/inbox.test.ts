/// <reference types="node" />
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { bannerText, createPushInbox } from './inbox.ts';

// Giống pushTicketId của gói chung (đã có test riêng ở đó)
const idOf = (d: Record<string, unknown> | null | undefined) =>
  ['ASSIGNED', 'REASSIGNED', 'CLOSED'].includes(d?.type as string) && /^[1-9]\d*$/.test(String(d?.ticketId)) ? Number(d!.ticketId) : undefined;
const msg = (eventId: string, ticketId = '101', type = 'ASSIGNED') => ({ type, ticketId, eventId, woCode: 'WO-000101', priority: 'P2' });

test('chạm thông báo: mở đúng WO một lần theo phiên + eventId; TEST không mở WO', () => {
  const inbox = createPushInbox(idOf);
  assert.equal(inbox.opened({ type: 'TEST' }, 31), 'test');
  assert.equal(inbox.opened(msg('9'), 31), 101);
  assert.equal(inbox.opened(msg('9'), 31), null); // getInitialNotification trả lại cùng thông báo
  assert.equal(inbox.opened(msg('10', '102', 'REASSIGNED'), 31), 102);
  assert.equal(inbox.opened(msg('9'), 32), 101); // phiên khác
  assert.equal(inbox.opened({ type: 'ASSIGNED', ticketId: 'abc', eventId: '11' }, 31), null);
});

test('chưa đăng nhập: giữ ID chờ, mở sau khi đăng nhập đúng một lần; đăng xuất bỏ chờ', () => {
  const inbox = createPushInbox(idOf);
  assert.equal(inbox.opened(msg('20', '105'), null), null);
  assert.equal(inbox.flush(31), 105);
  assert.equal(inbox.flush(31), null);
  inbox.opened(msg('21', '106'), null);
  inbox.reset();
  assert.equal(inbox.flush(31), null);
});

test('banner khi app đang mở', () => {
  assert.equal(bannerText(msg('1'), 101), 'Việc mới: WO-000101 (P2)');
  assert.equal(bannerText(msg('1', '101', 'REASSIGNED'), 101), 'WO-000101 được giao lại cho bạn (P2)');
  assert.equal(bannerText(msg('1', '101', 'CLOSED'), 101), 'WO-000101 đã được duyệt đóng');
  assert.equal(bannerText({ type: 'TEST' }, undefined), 'Thông báo thử đã tới máy này.');
  assert.equal(bannerText({ type: 'ASSIGNED', ticketId: 'x' }, undefined), null);
});
