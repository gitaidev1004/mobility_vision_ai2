<script setup>
import { computed } from 'vue'
import { useChargingStore } from '../stores/chargingStore'
import ChargerCard from '../components/ChargerCard.vue'

const store = useChargingStore()

// 화면이 저장소의 계산값을 그대로 쓴다. 같은 집계를 화면에서 다시 하면
// 통계 화면과 숫자가 어긋나기 시작한다.
const kpis = computed(() => [
  { label: '전체 충전기', value: store.total },
  { label: '충전 중', value: store.charging },
  { label: '이용 가능', value: store.available },
  { label: '완료 후 점유', value: store.finishing },
])
</script>

<template>
  <div class="wrap">
    <h1>충전소 현황</h1>
    <p class="sub">
      {{ store.stationCode }} ·
      <span v-if="store.staleSeconds !== null">{{ store.staleSeconds }}초 전 기준</span>
    </p>

    <div v-if="store.lastError" class="banner bad">
      {{ store.lastError }} — 아래 값은 마지막으로 받은 것이다.
    </div>
    <div v-if="store.staleChargers.length" class="banner warn">
      응답이 끊긴 충전기 {{ store.staleChargers.length }}대 —
      <span v-for="c in store.staleChargers" :key="c.chargerCode">
        {{ c.chargerCode }}({{ Math.floor(c.gapSeconds / 60) }}분)
      </span>
      · 이 구역의 판정은 '확인 필요'로 둔다.
    </div>

    <table class="kpi">
      <tr>
        <td v-for="k in kpis" :key="k.label">
          <div class="lab">{{ k.label }}</div>
          <div class="val">{{ k.value }}</div>
        </td>
      </tr>
    </table>

    <ChargerCard v-for="c in store.chargers" :key="c.chargerCode" :charger="c" />

    <p class="foot">
      <button class="btn" @click="store.syncNow()">지금 새로고침</button>
    </p>
  </div>
</template>

<style scoped>
h1 { font-size: 18px; }
.sub { color: #6b7280; font-size: 12px; margin-bottom: 12px; }
table.kpi { width: 100%; border-spacing: 8px 0; margin-bottom: 12px; }
table.kpi td { background: #fff; border: 1px solid #dfe3e8; border-radius: 6px; padding: 10px; width: 25%; }
.lab { font-size: 12px; color: #6b7280; }
.val { font-size: 22px; font-weight: 700; }
.foot { margin-top: 12px; }
</style>
