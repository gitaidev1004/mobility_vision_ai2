<script setup>
// 전체 화면의 뼈대. 로그인 화면에서는 헤더를 숨긴다.
import { computed } from 'vue'
import { useRoute } from 'vue-router'

import AppHeader from '@/components/AppHeader.vue'
import { useAuthStore } from '@/stores/authStore'

const route = useRoute()
const auth = useAuthStore()

const showHeader = computed(() => auth.isLoggedIn && route.name !== 'login')
</script>

<template>
  <AppHeader v-if="showHeader" />
  <main class="layout">
    <RouterView />
  </main>
</template>
