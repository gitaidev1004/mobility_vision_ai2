<script setup>
import { useParkingStore } from '@/stores/parkingStore'

/**
 * 데이터의 나이를 늘 보여 주는 표시기(4.6 (10)).
 *
 * 실시간 화면에서 가장 위험한 것은 틀린 숫자가 아니라 멈춘 숫자다. 틀린
 * 숫자는 한 번 헛걸음으로 끝나지만, 멈춘 숫자는 그 화면 전체를 믿게 만든
 * 채로 계속 틀린다. 그래서 숫자 옆에 '몇 초 전'을 반드시 붙인다.
 */
const store = useParkingStore()
</script>

<template>
  <div class="indicator">
    <span v-if="store.stale" class="badge bad">갱신 지연</span>
    <span v-else-if="store.loading" class="badge gray">갱신 중</span>
    <span v-else class="badge ok">정상</span>
    <span class="age">{{ store.ageLabel }}</span>
    <span v-if="store.consecutiveErrors > 0" class="err">
      연속 실패 {{ store.consecutiveErrors }}회
    </span>
  </div>
</template>

<style scoped>
.indicator { display: flex; align-items: center; gap: 8px; font-size: 12px; }
.age { color: #b9c2cf; }
.err { color: #ffb4a9; }
</style>
