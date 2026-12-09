<script setup>
import { onMounted, onUnmounted, computed } from 'vue'

import EventTable from '@/components/EventTable.vue'
import KpiRow from '@/components/KpiRow.vue'
import { useParkingStore } from '@/stores/parkingStore'

/**
 * 관리자 대시보드.
 *
 * 자동 갱신은 저장소가 담당한다. 화면이 직접 setInterval 을 걸면, 다른
 * 화면으로 옮긴 뒤에도 타이머가 살아남아 호출이 쌓인다.
 */
const store = useParkingStore()

onMounted(() => store.startAutoRefresh())
onUnmounted(() => store.stopAutoRefresh())

const updatedAt = computed(() =>
  store.lastUpdated
    ? store.lastUpdated.toLocaleTimeString('ko-KR', { hour12: false })
    : '—',
)

const refreshSeconds = Number(import.meta.env.VITE_REFRESH_INTERVAL ?? 10000) / 1000
</script>

<template>
  <div class="wrap">
    <h1 class="title">주차장 운영 현황</h1>
    <p class="subtitle">
      {{ updatedAt }} (Asia/Seoul) 기준 · 자동 갱신 {{ refreshSeconds }}초
    </p>

    <p v-if="store.errorMessage" class="alert err">{{ store.errorMessage }}</p>

    <KpiRow :summary="store.summary" />

    <div class="card">
      <div class="head">
        최근 입·출차 이벤트
        <span class="right">최근 {{ store.events.length }}건</span>
      </div>
      <div class="body">
        <EventTable :events="store.events" />
      </div>
    </div>

    <div class="card">
      <div class="head">AI 인식 품질 (금일)</div>
      <div class="body">
        <table class="grid">
          <tr>
            <th>자동 처리</th>
            <th>관리자 확인</th>
            <th>재촬영</th>
            <th class="num">자동 처리 비율</th>
          </tr>
          <tr>
            <td>{{ store.summary?.autoCount ?? 0 }}건</td>
            <td>{{ store.summary?.reviewCount ?? 0 }}건</td>
            <td>{{ store.summary?.retakeCount ?? 0 }}건</td>
            <td class="num">{{ store.autoRate }}%</td>
          </tr>
        </table>
        <p class="hint">
          자동 처리 비율이 갑자기 떨어지면 카메라 각도나 조명을 먼저 점검한다.
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.right { float: right; font-weight: 400; font-size: 12px; color: #6b7280; }
.hint { font-size: 12px; color: #6b7280; margin-top: 8px; }
</style>
