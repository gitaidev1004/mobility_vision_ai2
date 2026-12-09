<script setup>
import { computed, onMounted, ref } from 'vue'

import DemandChart from '@/components/DemandChart.vue'
import occupancyApi from '@/api/occupancyApi'
import { useParkingStore } from '@/stores/parkingStore'

const store = useParkingStore()
const date = ref('2026-04-14')
const rows = ref([])
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    rows.value = await occupancyApi.demand(store.lotId, date.value)
  } finally {
    loading.value = false
  }
}

onMounted(load)

const peak = computed(() =>
  rows.value.reduce(
    (best, row) => (row.parked > (best?.parked ?? -1) ? row : best),
    null,
  ),
)
const busiestEntry = computed(() =>
  rows.value.reduce(
    (best, row) => (row.entry > (best?.entry ?? -1) ? row : best),
    null,
  ),
)
</script>

<template>
  <section class="card">
    <h2>시간대별 주차 수요</h2>
    <div class="body">
      <div class="toolbar">
        <input type="date" v-model="date" />
        <button @click="load" :disabled="loading">조회</button>
      </div>
      <DemandChart v-if="rows.length" :rows="rows" />
      <p v-if="peak && busiestEntry" class="note">
        입차가 가장 많은 시각은 {{ busiestEntry.hour }}시({{ busiestEntry.entry }}대)
        이지만, 가장 붐비는 시각은 {{ peak.hour }}시({{ peak.parked }}대)다.
        증설 판단에 쓰는 값은 뒤쪽이다.
      </p>
    </div>
  </section>

  <section class="card">
    <h2>시간대별 상세</h2>
    <div class="body">
      <table>
        <thead>
          <tr><th>시각</th><th>입차</th><th>출차</th><th>순증</th><th>재차 대수</th></tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.hour" :class="{ peak: row.hour === peak?.hour }">
            <td>{{ String(row.hour).padStart(2, '0') }}시</td>
            <td class="num">{{ row.entry }}</td>
            <td class="num">{{ row.exit }}</td>
            <td class="num" :class="row.net >= 0 ? 'up' : 'down'">
              {{ row.net > 0 ? '+' : '' }}{{ row.net }}
            </td>
            <td class="num">{{ row.parked }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<style scoped>
.toolbar { margin-bottom: 10px; display: flex; gap: 8px; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th { background: #f3f4f6; text-align: left; padding: 6px 8px; font-size: 12px; }
td { border-bottom: 1px solid #eceef1; padding: 5px 8px; }
td.num { text-align: right; }
tr.peak { background: #fff7ed; font-weight: 700; }
.up { color: #15803d; }
.down { color: #b42318; }
.note { font-size: 12px; color: #6b7280; margin-top: 10px; }
</style>
