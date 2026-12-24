import type { WoDetail } from '@wo/shared';

const RENEW_MS = 5 * 60_000;
const expiry = (wo: WoDetail) => Date.parse(wo.evidences.flatMap((e) => e.images).find((i) => i.expiresAt)?.expiresAt ?? '');

/**
 * Link ảnh sống tối đa 10 phút và mỗi lần T03 ký link mới. Đổi khi link mới hết hạn muộn hơn link đang giữ từ 5 phút:
 * link trên trang luôn còn dùng được mà ảnh không tải lại mỗi 5 giây. So hai mốc của server, không dùng đồng hồ máy khách.
 */
export const linksNeedRenew = (held: WoDetail, fresh: WoDetail) => expiry(fresh) - expiry(held) >= RENEW_MS;
