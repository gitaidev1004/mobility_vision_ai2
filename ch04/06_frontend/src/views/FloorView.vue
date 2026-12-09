<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'

import CongestionBar from '@/components/CongestionBar.vue'
import occupancyApi from '@/api/occupancyApi'
import { useParkingStore } from '@/stores/parkingStore'

const props = defineProps({ floorNo: { type: String, required: true } })

const store = useParkingStore()
const zones = ref([])

const floor = computed(() =>
  store.floors.find((item) => item.floorNo === Number(props.floorNo)) ?? null,
)

async function load() {
  zones.value = await occupancyApi.zones(store.lotId, Number(props.floorNo))
}

onMounted(load)
watch(() => props.floorNo, load)
</script>

<template>
  <section class="card" v-if="floor">
    <h2>{{ floor.floorLabel }} 층별 현황</h2>
    <div class="body">
      <div class="kpi">
        <div>
          <div class="label">잔여</div>
          <div class="value" :class="`level-${floor.level}`">{{ floor.free }}</div>
        </div>
        <div>
          <div class="label">점유</div>
          <div class="value">{{ floor.occupied }}</div>
        </div>
        <div>
          <div class="label">확인 필요</div>
          <div class="value">{{ floor.uncertain }}</div>
        </div>
        <div>
          <div class="label">혼잡도</div>
          <div class="value" :class="`level-${floor.level}`">{{ floor.levelLabel }}</div>
        </div>
      </div>
      <CongestionBar
        :rate="floor.rate"
        :level="floor.level"
        :uncertain="floor.uncertain"
        :total="floor.total"
      />
    </div>
  </section>

  <section class="card">
    <h2>구역별 (카메라 단위)</h2>
    <div class="body">
      <table>
        <thead>
          <tr><th>구역</th><th>카메라</th><th>배치도</th></tr>
        </thead>
        <tbody>
          <tr v-for="zone in zones" :key="zone.zoneId">
            <td>{{ zone.zoneName }}</td>
            <td class="mono">{{ zone.cameraId }}</td>
            <td>
              <RouterLink :to="`/zones/${zone.zoneId}/map`">배치도 보기</RouterLink>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<style scoped>
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th { background: #f3f4f6; text-align: left; padding: 6px 8px; font-size: 12px; }
td { border-bottom: 1px solid #eceef1; padding: 6px 8px; }
.mono { font-family: monospace; }
</style>
