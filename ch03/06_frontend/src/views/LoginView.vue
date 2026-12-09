<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { useAuthStore } from '@/stores/authStore'

// 로그인 화면. 역할에 따라 첫 화면을 다르게 보낸다.
const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const loginId = ref('')
const password = ref('')

async function handleSubmit() {
  try {
    const profile = await auth.login(loginId.value, password.value)
    // 토큰이 만료돼 튕겨 온 경우에는 원래 보려던 화면으로 돌려보낸다.
    const redirect = route.query.redirect
    if (redirect) {
      router.replace(redirect)
      return
    }
    router.replace({
      name: profile.role === 'RESIDENT' ? 'resident-home' : 'admin-approval',
    })
  } catch (error) {
    // 메시지는 저장소가 들고 있으므로 여기서는 아무것도 하지 않는다.
  }
}
</script>

<template>
  <section class="login-card">
    <h1>아파트 방문 차량 관리</h1>
    <p class="muted">입주민과 관리사무소가 같은 화면을 쓴다. 역할에 따라 메뉴가 달라진다.</p>

    <form @submit.prevent="handleSubmit">
      <label>
        아이디
        <input v-model.trim="loginId" autocomplete="username" required />
      </label>
      <label>
        비밀번호
        <input v-model="password" type="password" autocomplete="current-password" required />
      </label>

      <p v-if="auth.errorMessage" class="message error">{{ auth.errorMessage }}</p>

      <button type="submit" :disabled="auth.loading">
        {{ auth.loading ? '확인 중…' : '로그인' }}
      </button>
    </form>
  </section>
</template>
