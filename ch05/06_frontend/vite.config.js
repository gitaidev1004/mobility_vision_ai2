import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 개발 중에는 프런트와 업무 서버의 포트가 다르다. 프록시를 두지 않으면
// 브라우저가 CORS 로 막는다. 운영에서는 같은 도메인 뒤에 두므로 이
// 설정이 필요 없고, 그래서 코드에는 절대 경로를 박지 않고 '/api' 만 쓴다.
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
    },
  },
})
