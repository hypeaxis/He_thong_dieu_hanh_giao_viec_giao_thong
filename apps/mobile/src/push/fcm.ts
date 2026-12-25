// Chỉ nạp khi EXPO_PUBLIC_PUSH_PROVIDER=FCM (xem ./index.ts); bản MOCK không có Firebase native.
import { PermissionsAndroid, Platform } from 'react-native';
import {
  AuthorizationStatus,
  getInitialNotification,
  getMessaging,
  getToken,
  hasPermission,
  onMessage,
  onNotificationOpenedApp,
  onTokenRefresh,
  setBackgroundMessageHandler,
  type RemoteMessage,
} from '@react-native-firebase/messaging';
import { requireNativeModule } from 'expo';
import firebase from '../../firebase.json';
import type { PushAdapter, PushPayload } from './index';

// modules/wo-notifications (Kotlin); đổi file đó phải build lại APK
const tray = requireNativeModule<{ cancelAll(): void; channelEnabled(id: string): boolean }>('WoNotifications');
const CHANNEL_ID = firebase['react-native'].messaging_android_notification_channel_id;

const messaging = getMessaging();
const data = (m: RemoteMessage | null) => (m?.data ?? {}) as PushPayload;

/** Gọi từ entry trước khi render. Thông báo có phần notification thì Android tự hiện khi app chạy nền. */
export function registerBackgroundHandler() {
  setBackgroundMessageHandler(messaging, async () => {});
}

// Công tắc thông báo của app trong Cài đặt, đúng cho mọi bản Android. Chưa cấp POST_NOTIFICATIONS (13+) thì cũng là tắt.
// Tắt riêng kênh "Giao việc" thì công tắc chung vẫn bật nhưng máy không báo việc mới, nên coi như tắt (M05)
const allowed = async () => (await hasPermission(messaging)) === AuthorizationStatus.AUTHORIZED && tray.channelEnabled(CHANNEL_ID);

export const fcmAdapter: PushAdapter = {
  // Android 13+ phải xin POST_NOTIFICATIONS lúc chạy; máy cũ hơn không có hộp thoại xin quyền
  async requestPermission() {
    if (Platform.OS === 'android' && Platform.Version >= 33) await PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS);
    return allowed();
  },
  hasPermission: allowed,
  // Registration token gửi vào pushToken của A05 (C09); không thay bằng Installation ID
  getToken: () => getToken(messaging),
  onTokenChange: (cb) => onTokenRefresh(messaging, cb),
  clearShown: () => tray.cancelAll(),
  // shortcut: app đang mở thì Android không tự hiện thông báo FCM; app tự báo qua cb. Cần banner hệ thống thì thêm notifee.
  onForeground: (cb) => onMessage(messaging, (m) => cb(data(m))),
  onOpened(cb) {
    getInitialNotification(messaging).then((m) => m && cb(data(m)));
    return onNotificationOpenedApp(messaging, (m) => cb(data(m)));
  },
};
