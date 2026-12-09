import { fileURLToPath, URL } from 'node:url'

import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

// 개발 서버와 두 백엔드로 가는 프록시를 함께 지정한다.
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    proxy: {
      // 업무 API 는 Spring Boot 로 보낸다.
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      // 인식 결과 이미지는 추론 서버가 들고 있다. 경로를 나눠 두면
      // 화면 코드에서 두 서버를 의식하지 않아도 된다.
      '/ai': {
        target: 'http://localhost:8000',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/ai/, ''),
      },
    },
  },
})
