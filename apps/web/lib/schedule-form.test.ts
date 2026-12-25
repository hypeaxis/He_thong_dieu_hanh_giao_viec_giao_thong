import { test } from 'node:test';
import assert from 'node:assert/strict';
import type { Schedule } from '@wo/shared';
import { changedFields, readSchedule, toDraft } from './schedule-form.ts';

const base: Schedule = { id: 7, title: 'Kiểm tra nguồn', priority: 'P3', ftUserId: 31, ftName: 'FT A', durationMinutes: 60, cronExpr: '0 30 8 * * *', isActive: false, nextRunAt: null, version: 2 };

test('sửa lịch: chỉ gửi trường đổi, không sửa gì thì không có trường nào', () => {
  const same = readSchedule(toDraft(base)).req!;
  assert.deepEqual(changedFields(base, same), {});
  const next = readSchedule({ ...toDraft(base), title: '  Đo điện  ', durationMinutes: '90', isActive: true }).req!;
  assert.deepEqual(changedFields(base, next), { title: 'Đo điện', durationMinutes: 90, isActive: true });
});

test('kiểm ô nhập của lịch: phút nguyên 1–525600, cron 6 phần, bắt buộc FT và ưu tiên', () => {
  const bad = (p: Partial<ReturnType<typeof toDraft>>) => Object.keys(readSchedule({ ...toDraft(base), ...p }).errors);
  for (const m of ['0', '525601', '1.5', '-1', '', 'abc']) assert.deepEqual(bad({ durationMinutes: m }), ['durationMinutes'], m);
  assert.deepEqual(bad({ durationMinutes: '525600' }), []);
  assert.deepEqual(bad({ cronExpr: '30 8 * * *' }), ['cronExpr']);
  assert.deepEqual(Object.keys(readSchedule({ ...toDraft(), title: ' ' }).errors), ['title', 'priority', 'ftUserId']);
});
