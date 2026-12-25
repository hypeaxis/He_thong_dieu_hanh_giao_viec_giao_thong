/// <reference types="node" />
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { appendUnique, countJobs, TILES, VIEWS } from './jobs.ts';

test('tải thêm bỏ việc trùng ticketId, giữ thứ tự server', () => {
  const a = [{ ticketId: 1 }, { ticketId: 2 }];
  assert.deepEqual(appendUnique(a, [{ ticketId: 2 }, { ticketId: 3 }]).map((w) => w.ticketId), [1, 2, 3]);
  assert.deepEqual(appendUnique([], [{ ticketId: 5 }]), [{ ticketId: 5 }]);
});

test('ô số đếm: lấy total của T02 theo đúng bộ lọc mà ô đó mở ra', async () => {
  const total: Record<string, number> = { '{"status":["WAITING_FT"]}': 3, '{"status":["IN_PROGRESS","PAUSED"]}': 2, '{"overdue":true}': 7 };
  const counts = await countJobs(async ({ page, size, ...filter }) => {
    assert.deepEqual([page, size], [0, 1]); // chỉ cần total, không tải cả danh sách
    return { items: [], page: 0, size: 1, total: total[JSON.stringify(filter)] };
  });
  assert.deepEqual(TILES.map((v, i) => [VIEWS[v].label, counts[i]]), [['Chờ nhận', 3], ['Đang thực hiện', 2], ['Quá hạn', 7]]);
});
