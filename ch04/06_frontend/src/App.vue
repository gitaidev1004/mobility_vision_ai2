<script setup>
import { onMounted, onUnmounted } from 'vue'
import { RouterLink, RouterView } from 'vue-router'

import RefreshIndicator from '@/components/RefreshIndicator.vue'
import { useParkingStore } from '@/stores/parkingStore'

// 주기 갱신은 앱이 뜰 때 한 번만 시작한다. 화면마다 따로 돌리면 라우터로
// 옮겨 다닐 때 타이머가 쌓여, 10분쯤 쓰면 초당 수십 번 호출이 나간다.
const store = useParkingStore()

onMounted(() => store.startPolling())
onUnmounted(() => store.stopPolling())
</script>

<template>
  <header class="topnav">
    <div class="brand">강남 센터빌딩 주차 안내</div>
    <nav>
      <RouterLink to="/">대시보드</RouterLink>
      <RouterLink to="/floors/1">층별 현황</RouterLink>
      <RouterLink to="/zones/1/map">주차면 배치도</RouterLink>
      <RouterLink to="/demand">수요 분석</RouterLink>
      <RouterLink to="/mismatch">불일치 점검</RouterLink>
      <RouterLink to="/guide">이용자 안내</RouterLink>
    </nav>
    <RefreshIndicator />
  </header>

  <main class="wrap">
    <RouterView />
  </main>
</template>

<style scoped>
.topnav {
  background: #1f2937;
  color: #fff;
  padding: 10px 20px;
  display: flex;
  align-items: center;
  gap: 18px;
}
.brand { font-weight: 700; }
nav { flex: 1; display: flex; gap: 14px; }
nav a { color: #b9c2cf; text-decoration: none; font-size: 13px; }
nav a.router-link-active { color: #fff; border-bottom: 2px solid #4c8dff; }
</style>
