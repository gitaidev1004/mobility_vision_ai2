import { createApp } from 'vue'
import { createPinia } from 'pinia'

import App from './App.vue'
import router from './router'
import './assets/main.css'

const app = createApp(App)

app.use(createPinia())
app.use(router)

// 화면에서 처리되지 않은 오류를 한곳에서 기록한다.
app.config.errorHandler = (error, instance, info) => {
  console.error('[Vue 오류]', info, error)
}

app.mount('#app')
