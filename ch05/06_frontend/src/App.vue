<script setup>
import { onMounted, onBeforeUnmount } from 'vue'
import { RouterLink, RouterView } from 'vue-router'
import { useChargingStore } from './stores/chargingStore'

// 폴링은 앱이 살아 있는 동안 한 줄기만 돈다. 화면마다 시작하면 화면을
// 옮길 때마다 타이머가 쌓인다.
const store = useChargingStore()
onMounted(() => store.startPolling(5000))
onBeforeUnmount(() => store.stopPolling())
</script>

<template>
  <div class="topnav">
    <div class="brand">전기차 충전 구역 관리</div>
    <nav class="menu">
      <RouterLink to="/dashboard">대시보드</RouterLink>
      <RouterLink to="/reservations">예약</RouterLink>
      <RouterLink to="/overstay">장기 점유</RouterLink>
      <RouterLink to="/notifications">알림</RouterLink>
      <RouterLink to="/stats">통계</RouterLink>
    </nav>
  </div>
  <RouterView />
</template>

<style scoped>
.topnav { background: #1f2937; color: #fff; padding: 10px 20px; }
.brand { font-weight: 700; }
.menu { margin-top: 4px; }
.menu a { color: #b9c2cf; margin-right: 14px; text-decoration: none; font-size: 13px; }
.menu a.router-link-active { color: #fff; border-bottom: 2px solid #4c8dff; padding-bottom: 2px; }
</style>
