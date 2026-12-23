import { useCallback, useEffect, useRef, useState } from 'react';
import { Alert, Pressable, StyleSheet, Text } from 'react-native';
import { router, usePathname, useRootNavigationState } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { pushTicketId } from '@wo/shared';
import { push, useSession } from '../session';
import { c, radius } from '../theme';
import { bannerText, createPushInbox, jobsChanged } from './inbox';

// Một hộp cho cả vòng đời app: getInitialNotification trả lại cùng thông báo sau khi nạp lại JS
const inbox = createPushInbox(pushTicketId);

/**
 * M05: chạm thông báo (nền hoặc khởi động nguội) thì mở đúng WO sau khi router sẵn sàng và đã đăng nhập;
 * app đang mở thì làm mới danh sách và hiện banner bấm được. Nội dung thông báo không dùng làm dữ liệu WO:
 * màn chi tiết luôn gọi T03 theo phiên hiện tại, 404 thì báo "Việc không còn được giao cho bạn".
 */
export function PushBridge() {
  const { user } = useSession();
  // Chờ rời màn đăng nhập: <Redirect href="/jobs"> ở đó replace sẽ đè lên màn chi tiết vừa mở
  const pathname = usePathname();
  const navReady = !!useRootNavigationState()?.key && pathname !== '/';
  // Ref để listener (đăng ký một lần) đọc được phiên và router mới nhất
  const live = useRef({ userId: null as number | null, navReady: false, want: null as number | null });
  const [banner, setBanner] = useState<{ text: string; ticketId: number | null; userId: number | null } | null>(null);
  const insets = useSafeAreaInsets();

  // Chỉ điều hướng khi router đã sẵn sàng và có phiên; danh sách nằm dưới để Back về danh sách
  const openPending = useCallback(() => {
    const l = live.current;
    if (!l.want || !l.userId || !l.navReady) return;
    const id = l.want;
    l.want = null;
    router.navigate('/jobs');
    router.push({ pathname: '/jobs/[id]', params: { id: String(id) } });
  }, []);

  useEffect(() => {
    const offOpened = push.onOpened((data) => {
      const r = inbox.opened(data, live.current.userId);
      if (r === 'test') Alert.alert('Thông báo thử', 'Máy này đã nhận được thông báo thử.');
      else if (r) {
        live.current.want = r;
        openPending();
      }
    });
    const offForeground = push.onForeground((data) => {
      jobsChanged();
      const id = pushTicketId(data);
      const text = bannerText(data, id);
      if (text) setBanner({ text, ticketId: id ?? null, userId: live.current.userId });
    });
    return () => {
      offOpened();
      offForeground();
    };
  }, [openPending]);

  // Đăng nhập xong (hoặc rời màn đăng nhập) thì mở WO đang chờ; đăng xuất thì bỏ chờ
  useEffect(() => {
    const l = live.current;
    const wasIn = l.userId !== null;
    l.userId = user?.id ?? null;
    l.navReady = navReady;
    if (user) l.want = inbox.flush(user.id) ?? l.want;
    else if (wasIn) {
      // Chỉ khi đăng xuất thật; lúc mới mở app user cũng null trong khi đọc phiên đã lưu
      inbox.reset();
      l.want = null;
    }
    openPending();
  }, [user, navReady, openPending]);

  useEffect(() => {
    if (!banner) return;
    const t = setTimeout(() => setBanner(null), 8000);
    return () => clearTimeout(t);
  }, [banner]);

  // Banner của phiên trước không hiện sau khi đổi tài khoản
  if (!banner || !user || banner.userId !== user.id) return null;
  return (
    <Pressable
      style={[s.banner, { top: insets.top + 8 }]}
      onPress={() => {
        setBanner(null);
        live.current.want = banner.ticketId;
        openPending();
      }}
      accessibilityRole="button"
      accessibilityLiveRegion="polite"
      accessibilityHint={banner.ticketId ? 'Mở chi tiết việc' : undefined}
    >
      <Text style={s.text}>{banner.text}</Text>
      {banner.ticketId && <Text style={s.open}>Mở</Text>}
    </Pressable>
  );
}

const s = StyleSheet.create({
  banner: {
    position: 'absolute',
    left: 12,
    right: 12,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    padding: 14,
    borderRadius: radius.card,
    backgroundColor: c.surface,
    borderWidth: 1,
    borderColor: c.brandText,
    elevation: 6,
  },
  text: { flex: 1, color: c.text, fontWeight: '600' },
  open: { color: c.brandText, fontWeight: '700' },
});
