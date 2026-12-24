// Bản MOCK phải build được khi chưa có cấu hình Google (M01, file 08).
// EXPO_PUBLIC_PUSH_PROVIDER=FCM và có google-services.json thì mới gắn Firebase vào bản native.
// Đổi biến này phải prebuild và build lại; đổi biến JS lúc chạy không đổi binary.
/* global __dirname */
const fs = require('node:fs');
const path = require('node:path');

const FIREBASE_PLUGINS = ['@react-native-firebase/app', '@react-native-firebase/messaging'];

module.exports = ({ config }) => {
  const wantFcm = process.env.EXPO_PUBLIC_PUSH_PROVIDER === 'FCM';
  const hasGoogle = fs.existsSync(path.join(__dirname, 'google-services.json'));
  if (wantFcm && !hasGoogle) throw new Error('EXPO_PUBLIC_PUSH_PROVIDER=FCM cần apps/mobile/google-services.json');
  if (wantFcm) return config;
  const { googleServicesFile: _omit, ...android } = config.android;
  return {
    ...config,
    android,
    plugins: config.plugins.filter((p) => !FIREBASE_PLUGINS.includes(Array.isArray(p) ? p[0] : p)),
  };
};
