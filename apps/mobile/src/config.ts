// Biến public theo file 10; không chứa bí mật. Đổi PUSH_PROVIDER phải build lại bản native (app.config.js).
export const DATA_MODE: 'FIXTURE' | 'HTTP' = process.env.EXPO_PUBLIC_DATA_MODE === 'HTTP' ? 'HTTP' : 'FIXTURE';
/** Bản release chỉ gọi được https://. Bản debug gọi được http://<IP LAN>:8080; điện thoại không gọi được localhost */
export const API_BASE_URL = process.env.EXPO_PUBLIC_API_BASE_URL ?? '';
export const PUSH_PROVIDER: 'MOCK' | 'FCM' = process.env.EXPO_PUBLIC_PUSH_PROVIDER === 'FCM' ? 'FCM' : 'MOCK';
