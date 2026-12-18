// Entry: đăng ký handler nền của FCM trước khi app render, rồi mới nạp Expo Router.
// Dùng require để giữ đúng thứ tự; bản MOCK không chạm vào Firebase.
import { PUSH_PROVIDER } from './src/config';

// eslint-disable-next-line @typescript-eslint/no-require-imports
if (PUSH_PROVIDER === 'FCM') require('./src/push/fcm').registerBackgroundHandler();
// eslint-disable-next-line @typescript-eslint/no-require-imports
require('expo-router/entry');
