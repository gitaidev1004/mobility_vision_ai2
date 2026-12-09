import { createApp } from 'vue'
import { createPinia } from 'pinia'

import App from './App.vue'
import router from './router'
import { useAuthStore } from './stores/authStore'
import './assets/main.css'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)

// 라우터를 붙이기 전에 저장된 로그인 정보를 되살린다. 순서가 바뀌면
// 새로 고침 직후 첫 경로 검사가 '로그인 안 됨'으로 판정해 로그인
// 화면으로 튕긴다.
useAuthStore(pinia).restore()

app.use(router)

app.config.errorHandler = (error, instance, info) => {
  console.error('[Vue 오류]', info, error)
}

app.mount('#app')
