import { fileURLToPath, URL } from 'node:url'

import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

// 개발 중에는 업무 서버(8080)로 프록시한다. 프런트와 백엔드를 같은
// 출처로 보이게 하면 CORS 설정을 개발·운영에서 다르게 둘 필요가 없다.
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': { target: 'http://localhost:8080', changeOrigin: true },
    },
  },
})
