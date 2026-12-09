import { fileURLToPath, URL } from 'node:url'

import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

// Vite 설정. 개발 서버 포트와 백엔드 프록시를 함께 지정한다.
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      // '@/views/HomeView.vue' 처럼 짧은 경로로 import 할 수 있게 한다.
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    // 프록시를 쓰면 브라우저 입장에서는 같은 출처가 되므로 CORS 문제가 사라진다.
    // 백엔드에도 CORS 설정을 함께 두는 이유는 배포 환경을 대비하기 위해서다.
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
