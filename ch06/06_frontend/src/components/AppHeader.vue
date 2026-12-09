<script setup>
import { onMounted, onUnmounted } from 'vue'
import { useVerifyStore } from '@/stores/verifyStore'

// 확인 대기 건수는 어느 화면에 있든 보여야 한다. 헤더에 두면 담당자가
// 다른 일을 하다가도 바로 알아챈다.
const verify = useVerifyStore()

onMounted(() => {
  verify.loadPending()
  verify.startPolling(10000)
})
onUnmounted(() => verify.stopPolling())
</script>

<template>
  <header class="topnav">
    <div class="brand">렌터카 인수·반납 관리</div>
    <nav class="menu">
      <RouterLink to="/dashboard">대시보드</RouterLink>
      <RouterLink to="/reservations">예약</RouterLink>
      <RouterLink to="/vehicles">차량</RouterLink>
      <RouterLink to="/verifications">
        확인 요청
        <span v-if="verify.count" class="badge">{{ verify.count }}</span>
      </RouterLink>
    </nav>
  </header>
</template>

<style scoped>
.topnav { background: #1f2937; color: #fff; padding: 10px 20px; }
.brand { font-size: 15px; font-weight: 700; }
.menu { margin-top: 5px; font-size: 13px; }
.menu a { color: #b9c2cf; margin-right: 16px; text-decoration: none; }
.menu a.router-link-active { color: #fff; border-bottom: 2px solid #4c8dff; }
.badge { background: #dc2626; color: #fff; border-radius: 9px; padding: 1px 6px;
         font-size: 11px; margin-left: 4px; }
</style>
