/// <reference types="node" />
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { draftKey, drafts, fitPixels, forgetTicket, imageLinks, judgeAfterError, keepDraftsOf, MAX_PIXELS, photoProblem, resetUploads, reuseLink, settleDraft, type Photo, UploadCountError, uploadPending } from './evidence.ts';

const sent = { assignmentNo: 2, version: 7 };
const ev = (assignmentNo: number) => ({ assignmentNo }) as never;
const wo = (status: string, assignmentNo: number, version: number, evidences: number[] = []) =>
  ({ status, assignmentNo, version, evidences: evidences.map(ev) }) as never;

test('T10 lỗi: đọc lại T03 rồi quyết định, không tự gửi lại', () => {
  assert.equal(judgeAfterError(sent, 'gone'), 'gone');
  // lần gửi trước đã tới server: đang chờ duyệt, hoặc CD đã đóng
  assert.equal(judgeAfterError(sent, wo('PENDING_APPROVAL', 2, 8, [2])), 'submitted');
  assert.equal(judgeAfterError(sent, wo('CLOSED', 2, 9, [2])), 'submitted');
  // CD trả việc và giao lượt mới: nháp lượt cũ không dùng nữa
  assert.equal(judgeAfterError(sent, wo('WAITING_FT', 3, 9, [2])), 'submitted');
  assert.equal(judgeAfterError(sent, wo('IN_PROGRESS', 3, 10, [1])), 'gone');
  assert.equal(judgeAfterError(sent, wo('PAUSED', 2, 8, [1])), 'blocked');
  assert.equal(judgeAfterError(sent, wo('IN_PROGRESS', 2, 7, [1])), 'retry');
  // cảnh báo mới làm tăng version: hỏi lại người dùng
  assert.equal(judgeAfterError(sent, wo('IN_PROGRESS', 2, 8, [1])), 'changed');
});

test('thu nhỏ giữ tỷ lệ về ≤ 20 triệu pixel, ảnh nhỏ giữ nguyên', () => {
  assert.deepEqual(fitPixels(4000, 3000), { width: 4000, height: 3000 });
  const r = fitPixels(6000, 4000);
  assert.ok(r.width * r.height <= MAX_PIXELS);
  assert.ok(Math.abs(r.width / r.height - 1.5) < 0.001);
  assert.equal(photoProblem({ sizeBytes: 5_242_881, width: 10, height: 10 }) !== null, true);
  assert.equal(photoProblem({ sizeBytes: 0, width: 10, height: 10 }) !== null, true);
  assert.equal(photoProblem({ sizeBytes: 100, width: 6000, height: 4000 }) !== null, true);
  assert.equal(photoProblem({ sizeBytes: 100, width: 4800, height: 3200 }), null);
});

const photo = (id: string, status: Photo['status'] = 'ready', objectKey?: string): Photo =>
  ({ id, uri: 'file:///' + id, contentType: 'image/jpeg', sizeBytes: 10, width: 1, height: 1, status, objectKey });
const slot = (k: string) => ({ objectKey: k, putUrl: 'http://x/' + k, headers: {}, expiresAt: '' });

test('tải ảnh: chỉ xin link cho ảnh chưa xong, ảnh lỗi giữ lại, không tự bỏ', async () => {
  const asked: number[] = [];
  const r = await uploadPending({
    photos: [photo('a', 'done', 'k0'), photo('b'), photo('c', 'error')],
    issue: async (files) => (asked.push(files.length), { uploads: [slot('kb'), slot('kc')] }),
    put: async (_s, p) => {
      if (p.id === 'c') throw new Error('403');
    },
    onChange: () => {},
  });
  assert.deepEqual(asked, [2]);
  assert.equal(r.ok, false);
  assert.deepEqual(r.photos.map((p) => [p.id, p.status, p.objectKey]), [['a', 'done', 'k0'], ['b', 'done', 'kb'], ['c', 'error', undefined]]);
  assert.deepEqual(resetUploads(r.photos).map((p) => [p.status, p.objectKey]), [['ready', undefined], ['ready', undefined], ['ready', undefined]]);
});

test('không nộp được: việc tạm dừng ở máy khác thì giữ nháp và xin lại link ảnh; mất việc hoặc sang lượt thì bỏ nháp', () => {
  const key = draftKey(31, 101, 2);
  drafts.set(key, { text: 'đã thay cầu chì', photos: [photo('a', 'done', 'k0')] });
  settleDraft(key, 'blocked');
  assert.equal(drafts.get(key)?.text, 'đã thay cầu chì');
  assert.deepEqual(drafts.get(key)?.photos.map((p) => [p.id, p.status, p.objectKey]), [['a', 'ready', undefined]]);
  settleDraft(key, 'gone');
  assert.equal(drafts.has(key), false);
  // chưa có nháp thì không tạo nháp rỗng
  settleDraft(key, 'blocked');
  assert.equal(drafts.has(key), false);
});

test('đăng nhập lại sau khi hết phiên: đúng FT thì còn nháp, FT khác thì không thấy gì', () => {
  drafts.clear();
  drafts.set(draftKey(3, 101, 1), { text: 'đang gõ', photos: [photo('a')] });
  assert.equal(keepDraftsOf(3), true);
  assert.equal(drafts.get(draftKey(3, 101, 1))?.text, 'đang gõ');
  assert.equal(keepDraftsOf(31), false); // mã 31 bắt đầu bằng 3, không được lẫn
  drafts.set(draftKey(31, 101, 1), { text: 'x', photos: [] });
  assert.equal(keepDraftsOf(3), false);
  assert.equal(drafts.size, 0);
});

test('mất việc: bỏ nháp mọi lượt của đúng việc đó, giữ nháp việc khác', () => {
  drafts.clear();
  for (const [t, n] of [[10, 1], [10, 2], [101, 1]]) drafts.set(draftKey(3, t, n), { text: 'x', photos: [] });
  imageLinks.set('k', {} as never);
  forgetTicket(3, 10); // mã 101 bắt đầu bằng 10, không được lẫn
  assert.deepEqual([...drafts.keys()], [draftKey(3, 101, 1)]);
  assert.equal(imageLinks.size, 0);
  drafts.clear();
});

test('tải ảnh: số link lệch số ảnh thì dừng, không PUT', async () => {
  let puts = 0;
  await assert.rejects(
    uploadPending({ photos: [photo('a'), photo('b')], issue: async () => ({ uploads: [slot('k')] }), put: async () => void puts++, onChange: () => {} }),
    UploadCountError,
  );
  assert.equal(puts, 0);
});

test('tải ảnh: rời màn giữa chừng thì không PUT ảnh sau và không báo đủ để nộp', async () => {
  let left = false;
  const puts: string[] = [];
  const run = (n: number) =>
    uploadPending({
      photos: ['a', 'b', 'c'].slice(0, n).map((id) => photo(id)),
      issue: async (files) => ({ uploads: files.map((_, i) => slot('k' + i)) }),
      put: async (_s, p) => {
        puts.push(p.id);
        left = true; // bấm Back khi ảnh này đang tải
      },
      onChange: () => {},
      stopped: () => left,
    });
  const r = await run(3);
  assert.deepEqual(puts, ['a']);
  assert.equal(r.ok, false);
  assert.deepEqual(r.photos.map((p) => p.status), ['done', 'ready', 'ready']);
  // rời màn đúng lúc tải ảnh cuối: đủ ảnh nhưng vẫn không được nộp ngầm
  left = false;
  assert.equal((await run(1)).ok, false);
});

test('link ảnh đã nộp: giữ link cũ tới khi link mới hết hạn muộn hơn 5 phút; bỏ link hỏng thì lấy link mới', () => {
  const link = (sig: string, expiresAt: string | null) => ({ objectKey: 'k', getUrl: expiresAt && 'http://m/k?' + sig, expiresAt, errorCode: null });
  assert.equal(reuseLink(link('1', '2026-12-25T00:10:00Z')).getUrl, 'http://m/k?1');
  assert.equal(reuseLink(link('2', '2026-12-25T00:14:59Z')).getUrl, 'http://m/k?1');
  assert.equal(reuseLink(link('', null)).getUrl, 'http://m/k?1'); // kho ảnh lỗi: link đang giữ còn dùng được
  assert.equal(reuseLink(link('3', '2026-12-25T00:15:00Z')).getUrl, 'http://m/k?3');
  imageLinks.delete('k');
  assert.equal(reuseLink(link('4', '2026-12-25T00:15:01Z')).getUrl, 'http://m/k?4');
});
