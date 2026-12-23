// Chỉ nạp khi EXPO_PUBLIC_PUSH_PROVIDER=FCM (xem ./index.ts); bản MOCK không có Firebase native.
import { PermissionsAndroid, Platform } from 'react-native';
import {
  getInitialNotification,
  getMessaging,
  getToken,
  onMessage,
  onNotificationOpenedApp,
  onTokenRefresh,
  setBackgroundMessageHandler,
  type RemoteMessage,
} from '@react-native-firebase/messaging';
import type { PushAdapter, PushPayload } from './index';

const messaging = getMessaging();
const data = (m: RemoteMessage | null) => (m?.data ?? {}) as PushPayload;

/** Gọi từ entry trước khi render. Thông báo có phần notification thì Android tự hiện khi app chạy nền. */
export function registerBackgroundHandler() {
  setBackgroundMessageHandler(messaging, async () => {});
}

export const fcmAdapter: PushAdapter = {
  // Android 13+ phải xin POST_NOTIFICATIONS lúc chạy; máy cũ hơn trả true luôn
  async requestPermission() {
    if (Platform.OS !== 'android' || Platform.Version < 33) return true;
    const res = await PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS);
    return res === PermissionsAndroid.RESULTS.GRANTED;
  },
  async hasPermission() {
    if (Platform.OS !== 'android' || Platform.Version < 33) return true;
    return PermissionsAndroid.check(PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS);
  },
  // Registration token gửi vào pushToken của A05 (C09); không thay bằng Installation ID
  getToken: () => getToken(messaging),
  onTokenChange: (cb) => onTokenRefresh(messaging, cb),
  // shortcut: app đang mở thì Android không tự hiện thông báo FCM; app tự báo qua cb. Cần banner hệ thống thì thêm notifee.
  onForeground: (cb) => onMessage(messaging, (m) => cb(data(m))),
  onOpened(cb) {
    getInitialNotification(messaging).then((m) => m && cb(data(m)));
    return onNotificationOpenedApp(messaging, (m) => cb(data(m)));
  },
};
