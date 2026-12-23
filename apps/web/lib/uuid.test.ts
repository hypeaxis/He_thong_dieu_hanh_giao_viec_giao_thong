import { test } from 'node:test';
import assert from 'node:assert/strict';
import { uuidV4 } from './uuid.ts';

test('uuidV4 đúng dạng v4 và không trùng', () => {
  const ids = new Set(Array.from({ length: 200 }, uuidV4));
  assert.equal(ids.size, 200);
  for (const id of ids) assert.match(id, /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
});
