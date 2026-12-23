import { test } from 'node:test';
import assert from 'node:assert/strict';
import { canOpen } from './routes.ts';

test('quyền vào trang theo vai trò (file 07 mục 1)', () => {
  const cases: [string, boolean, boolean][] = [
    // đường dẫn, ADMIN, CD
    ['/dashboard', true, true],
    ['/tickets', true, true],
    ['/tickets/101', true, true],
    ['/tickets/new', false, true],
    ['/upstream', true, true],
    ['/schedules', true, false],
    ['/users', true, false],
    ['/users/31/history', true, true],
    ['/users/31/devices', true, false],
    ['/khong-co', false, false],
  ];
  for (const [path, admin, cd] of cases) {
    assert.equal(canOpen(path, 'ADMIN'), admin, `ADMIN ${path}`);
    assert.equal(canOpen(path, 'CD'), cd, `CD ${path}`);
    assert.equal(canOpen(path, 'FT'), false, `FT ${path}`);
  }
});
