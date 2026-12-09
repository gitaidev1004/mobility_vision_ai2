<script setup>
// 전체 화면의 뼈대. 상단 헤더와 본문 영역으로 나눈다.
import AppHeader from '@/components/AppHeader.vue'
</script>

<template>
  <AppHeader />
  <main class="layout">
    <!-- 현재 경로에 해당하는 화면이 이 자리에 그려진다. -->
    <RouterView />
  </main>
</template>
