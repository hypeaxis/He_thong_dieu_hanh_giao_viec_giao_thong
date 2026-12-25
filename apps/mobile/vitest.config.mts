import { defineConfig } from 'vitest/config';

// Chỉ cho test cần React (.test.tsx), phần native được giả. Test hàm thuần (.test.ts) vẫn chạy bằng node --test
export default defineConfig({ test: { environment: 'jsdom', include: ['src/**/*.test.tsx'] } });
