import { test } from 'node:test';
import assert from 'node:assert/strict';
import { formatDue, formatDuration, isOverdue, pushTicketId, vnInputToIso, vnInputValue } from './format.ts';

test('ô hạn nhập theo giờ Việt Nam, đổi ra UTC bất kể múi giờ máy', () => {
  assert.equal(vnInputToIso('2026-12-21T11:00'), '2026-12-21T04:00:00.000Z');
  assert.equal(vnInputToIso('2026-12-22T03:30'), '2026-12-21T20:30:00.000Z'); // qua ngày
  assert.equal(vnInputValue(Date.parse('2026-12-21T04:00:00Z')), '2026-12-21T11:00');
  for (const bad of ['', '2026-12-21', '2026-02-30T10:00', '2026-12-21T25:00', '21/12/2026 11:00']) {
    assert.equal(vnInputToIso(bad), null, bad);
  }
});

test('thời gian xử lý: 1.020 giây là 00:17:00, 0 khác chưa có, quá 24 giờ không quay vòng', () => {
  assert.deepEqual([1020, 0, null, 90_061].map(formatDuration), ['00:17:00', '00:00:00', '—', '25:01:01']);
});

test('pushTicketId: chỉ nhận loại có WO và ticketId số dương dạng chuỗi', () => {
  assert.equal(pushTicketId({ type: 'ASSIGNED', ticketId: '101', eventId: '9', woCode: 'WO-000101', priority: 'P1' }), 101);
  assert.equal(pushTicketId({ type: 'CLOSED', ticketId: '7' }), 7);
  for (const bad of [{ type: 'TEST' }, { type: 'ASSIGNED' }, { type: 'ASSIGNED', ticketId: '0' }, { type: 'ASSIGNED', ticketId: '12a' }, { type: 'ASSIGNED', ticketId: 12 }, { type: 'X', ticketId: '1' }, null, undefined]) {
    assert.equal(pushTicketId(bad), undefined, JSON.stringify(bad));
  }
});

test('hạn: chưa có hạn không quá hạn, WO đã kết thúc không quá hạn, giờ hiển thị theo Việt Nam', () => {
  const past = '2026-01-01T00:00:00Z';
  assert.equal(formatDue(null), 'Chưa có hạn');
  assert.match(formatDue(past), /07:00/); // UTC+7
  assert.equal(isOverdue({ dueAt: null, status: 'IN_PROGRESS' }), false);
  assert.equal(isOverdue({ dueAt: past, status: 'PAUSED' }), true); // tạm dừng vẫn tính quá hạn (câu #25)
  assert.equal(isOverdue({ dueAt: past, status: 'CLOSED' }), false);
  assert.equal(isOverdue({ dueAt: past, status: 'REJECTED_BY_CD' }), false);
});
