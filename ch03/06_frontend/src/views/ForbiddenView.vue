<script setup>
// 권한이 없는 경로로 들어왔을 때 보여 주는 화면.
import { useRouter } from 'vue-router'

import { useAuthStore } from '@/stores/authStore'

const auth = useAuthStore()
const router = useRouter()

function goHome() {
  router.replace({ name: auth.isStaff ? 'admin-approval' : 'resident-home' })
}
</script>

<template>
  <section class="card center">
    <h2>접근할 수 없는 화면입니다</h2>
    <p class="muted">
      지금 로그인한 계정({{ auth.profile?.roleLabel }})에는 이 화면을 볼 권한이 없습니다.
      다른 계정으로 보려면 로그아웃한 뒤 다시 로그인해 주세요.
    </p>
    <button type="button" @click="goHome">내 첫 화면으로</button>
  </section>
</template>
