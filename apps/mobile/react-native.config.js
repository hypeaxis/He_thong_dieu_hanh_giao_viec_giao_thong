// Bản MOCK không gắn mã native Firebase (M01, file 08); app.config.js đã bỏ plugin, file này bỏ autolinking.
// Đổi EXPO_PUBLIC_PUSH_PROVIDER phải build lại bản native.
const fcm = process.env.EXPO_PUBLIC_PUSH_PROVIDER === 'FCM';
const off = { platforms: { android: null, ios: null } };

module.exports = {
  dependencies: fcm ? {} : { '@react-native-firebase/app': off, '@react-native-firebase/messaging': off },
};
