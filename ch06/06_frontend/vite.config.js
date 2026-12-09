import { fileURLToPath, URL } from 'node:url'

import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

// 업무 서버(8080)와 AI 서버(8000)를 모두 프록시한다.
// 화면이 AI 서버를 직접 부르는 경로는 인식 미리보기 하나뿐이다. 업무 판정은
// 반드시 업무 서버를 거치게 해야 화면과 저장 결과가 갈라지지 않는다.
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
    port: 5173,
    proxy: {
      '/api/v1/rental': { target: 'http://localhost:8080', changeOrigin: true },
      '/api/v1/recognition': { target: 'http://localhost:8000', changeOrigin: true },
    },
  },
})
