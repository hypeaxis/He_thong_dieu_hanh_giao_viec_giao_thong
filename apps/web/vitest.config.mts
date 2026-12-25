import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vitest/config';

// Test giao diện chạy với dữ liệu mẫu, không cần backend. Test hàm thuần vẫn ở lib/ và chạy bằng node --test
export default defineConfig({
  resolve: { alias: { '@': fileURLToPath(new URL('.', import.meta.url)) } },
  test: { environment: 'jsdom', include: ['test/**/*.test.tsx'] },
});
