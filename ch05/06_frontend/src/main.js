import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import './assets/base.css'

const app = createApp(App)
app.use(createPinia())
app.use(router)

// 어느 화면에서든 처리되지 않은 오류를 한곳에서 받는다. 운영에서는
// 여기서 수집 서버로 보낸다. 화면마다 try/catch 를 흩어 두면 빠뜨린
// 곳이 반드시 생긴다.
app.config.errorHandler = (err, instance, info) => {
  console.error('[ui] 처리되지 않은 오류', info, err)
}

app.mount('#app')
