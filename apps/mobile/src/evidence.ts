import type { EvidenceImage, UploadBatch, UploadFile, UploadSlot, WoDetail } from '@wo/shared';

// Không import Expo để node chạy được test.

/** Ảnh bằng chứng đã chuẩn bị (JPEG, đã thu nhỏ). objectKey chỉ có sau khi PUT 2xx */
export interface Photo {
  id: string;
  uri: string;
  contentType: UploadFile['contentType'];
  sizeBytes: number;
  width: number;
  height: number;
  status: 'ready' | 'uploading' | 'done' | 'error';
  objectKey?: string;
  error?: string;
}

/** Nháp hoàn thành theo FT + việc + lượt, chỉ nằm trong bộ nhớ (M04). Xóa khi đăng xuất; hết phiên thì giữ cho đúng FT đăng nhập lại */
export const drafts = new Map<string, { text: string; photos: Photo[] }>();
export const draftKey = (userId: number, ticketId: number, assignmentNo: number) => `${userId}:${ticketId}:${assignmentNo}`;

/** Lúc đăng nhập: bỏ nháp của FT khác. false: không còn nháp nào, xóa được file ảnh trên máy */
export function keepDraftsOf(userId: number): boolean {
  for (const k of drafts.keys()) if (!k.startsWith(`${userId}:`)) drafts.delete(k);
  return drafts.size > 0;
}

/** Link xem ảnh đã nộp đang giữ, theo objectKey; xóa cùng nháp khi hết phiên */
export const imageLinks = new Map<string, EvidenceImage>();

/** Mất việc (404 hoặc về CD): bỏ nháp mọi lượt của việc đó và link ảnh (M03). Link của việc khác được cấp lại khi mở */
export function forgetTicket(userId: number, ticketId: number) {
  for (const k of drafts.keys()) if (k.startsWith(`${userId}:${ticketId}:`)) drafts.delete(k);
  imageLinks.clear();
}

const RENEW_MS = 5 * 60_000;

/**
 * Link sống tối đa 10 phút và mỗi lần T03 ký link mới; đổi link là tải lại cả ảnh. Giữ link cũ tới khi link mới
 * hết hạn muộn hơn từ 5 phút, như web. So hai mốc của server, không dùng đồng hồ điện thoại.
 */
export function reuseLink(img: EvidenceImage): EvidenceImage {
  const held = imageLinks.get(img.objectKey);
  if (held && !(Date.parse(img.expiresAt ?? '') - Date.parse(held.expiresAt ?? '') >= RENEW_MS)) return held;
  if (img.getUrl) imageLinks.set(img.objectKey, img);
  return img;
}

export const MAX_DESCRIPTION = 2000;
// Giới hạn ảnh của hợp đồng (04 mục 4, C08)
export const MAX_IMAGES = 5;
export const MAX_IMAGE_BYTES = 5_242_880;
export const MAX_PIXELS = 20_000_000;

/** Thu nhỏ giữ tỷ lệ để rộng × cao ≤ 20 triệu pixel; ảnh đã nhỏ hơn giữ nguyên */
export function fitPixels(width: number, height: number): { width: number; height: number } {
  if (width * height <= MAX_PIXELS) return { width, height };
  const k = Math.sqrt(MAX_PIXELS / (width * height));
  return { width: Math.floor(width * k), height: Math.floor(height * k) };
}

/** Lỗi của một ảnh trước khi xin link (M04 bước 2); null là hợp lệ */
export function photoProblem(p: Pick<Photo, 'sizeBytes' | 'width' | 'height'>): string | null {
  if (!(p.sizeBytes >= 1 && p.sizeBytes <= MAX_IMAGE_BYTES)) return 'Ảnh quá 5 MB sau khi nén, chọn ảnh khác.';
  if (p.width * p.height > MAX_PIXELS) return 'Ảnh quá 20 triệu điểm ảnh.';
  return null;
}

/** T09 trả số link khác số ảnh: sai hợp đồng, gửi lại cũng không giúp gì */
export class UploadCountError extends Error {}

/**
 * Tải các ảnh chưa xong (M04 bước 3–4): một lần T09 cho tất cả, rồi PUT tuần tự.
 * Ảnh lỗi giữ lại với trạng thái error để người dùng thử lại hoặc tự bỏ; không tự bỏ ảnh.
 * Lỗi của T09 (409, 422, mất mạng) ném ra cho màn hình xử lý.
 * stopped: người dùng đã rời màn; không PUT ảnh tiếp theo và trả ok = false để không nộp ngầm (E13).
 */
export async function uploadPending(d: {
  photos: Photo[];
  issue: (files: UploadFile[]) => Promise<UploadBatch>;
  put: (slot: UploadSlot, photo: Photo) => Promise<void>;
  onChange: (photos: Photo[]) => void;
  stopped?: () => boolean;
}): Promise<{ photos: Photo[]; ok: boolean }> {
  const out = d.photos.map((p) => ({ ...p }));
  const pending = out.filter((p) => p.status !== 'done');
  if (pending.length === 0) return { photos: out, ok: true };
  const { uploads } = await d.issue(pending.map((p) => ({ contentType: p.contentType, sizeBytes: p.sizeBytes })));
  // Ghép uploads[i] với file[i]; lệch số là sai hợp đồng, không PUT gì
  if (uploads.length !== pending.length) throw new UploadCountError('Máy chủ trả số link không khớp số ảnh.');
  let ok = true;
  for (const [i, p] of pending.entries()) {
    if (d.stopped?.()) break;
    Object.assign(p, { status: 'uploading', error: undefined });
    d.onChange(out.map((x) => ({ ...x })));
    try {
      await d.put(uploads[i], p);
      Object.assign(p, { status: 'done', objectKey: uploads[i].objectKey });
    } catch {
      ok = false;
      Object.assign(p, { status: 'error', objectKey: undefined, error: 'Chưa tải lên được.' });
    }
    d.onChange(out.map((x) => ({ ...x })));
  }
  return { photos: out, ok: ok && !d.stopped?.() };
}

/** Lần tải đã dừng vì rời màn: ảnh dở dang về trạng thái chờ, ảnh đã xong giữ khóa */
export const settleUploads = (photos: Photo[]): Photo[] => photos.map((p) => (p.status === 'uploading' ? { ...p, status: 'ready' } : p));

/** Bỏ khóa đã tải để lần gửi sau xin link mới (version đổi hoặc server từ chối ảnh) */
export const resetUploads = (photos: Photo[]): Photo[] => photos.map((p) => ({ ...p, status: 'ready', objectKey: undefined, error: undefined }));

/**
 * Sau khi T10 lỗi (409 hoặc mất phản hồi), đọc lại T03 rồi quyết định, không tự gửi lại (M04):
 * - submitted: lượt này đã nộp (lần gửi trước đã tới server), không gửi nữa
 * - retry: chưa có gì đổi, người dùng bấm lại với cùng version
 * - changed: vẫn đang làm đúng lượt nhưng version đổi (vd có cảnh báo mới), người dùng xem rồi xác nhận gửi với version mới
 * - blocked: vẫn đúng lượt nhưng không còn ở IN_PROGRESS (tạm dừng ở máy khác), giữ nháp để làm tiếp
 * - gone: 404 hoặc đã sang lượt khác, bỏ nháp
 */
export type SubmitOutcome = 'submitted' | 'retry' | 'changed' | 'blocked' | 'gone';

export function judgeAfterError(
  sent: { assignmentNo: number; version: number },
  now: Pick<WoDetail, 'status' | 'assignmentNo' | 'version' | 'evidences'> | 'gone',
): SubmitOutcome {
  if (now === 'gone') return 'gone';
  if (now.evidences.some((e) => e.assignmentNo === sent.assignmentNo)) return 'submitted';
  if (now.assignmentNo !== sent.assignmentNo) return 'gone';
  if (now.status !== 'IN_PROGRESS') return 'blocked';
  return now.version === sent.version ? 'retry' : 'changed';
}

/** Không nộp được nữa: tạm dừng thì giữ nháp, bỏ khóa ảnh vì link gắn version cũ; mất việc hoặc sang lượt khác thì bỏ nháp */
export function settleDraft(key: string, outcome: 'blocked' | 'gone') {
  const draft = drafts.get(key);
  if (outcome === 'blocked' && draft) drafts.set(key, { ...draft, photos: resetUploads(draft.photos) });
  else drafts.delete(key);
}
