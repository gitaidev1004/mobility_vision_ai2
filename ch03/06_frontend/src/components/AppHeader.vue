<script setup>
// 역할에 맞는 메뉴만 그리는 상단 머리글.
import { useRouter } from 'vue-router'

import { useAuthStore } from '@/stores/authStore'

const auth = useAuthStore()
const router = useRouter()

function handleLogout() {
  auth.logout()
  router.push({ name: 'login' })
}
</script>

<template>
  <header class="topbar">
    <div class="brand">아파트 방문 차량 관리</div>

    <nav class="menu">
      <!-- menus 는 authStore 가 역할에 따라 만들어 준다. 화면은 v-if 를
           늘어놓지 않고 목록만 돌린다. -->
      <RouterLink
        v-for="item in auth.menus"
        :key="item.name"
        :to="{ name: item.name }"
        class="menu-item"
      >
        {{ item.label }}
      </RouterLink>
    </nav>

    <div class="who">
      <span class="name">{{ auth.profile?.userName }}</span>
      <span class="role">{{ auth.profile?.roleLabel }}</span>
      <span v-if="auth.householdName" class="household">{{ auth.householdName }}</span>
      <button type="button" class="link" @click="handleLogout">로그아웃</button>
    </div>
  </header>
</template>
