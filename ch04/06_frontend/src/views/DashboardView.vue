<script setup>
import { computed } from 'vue'

import FloorCard from '@/components/FloorCard.vue'
import { useParkingStore } from '@/stores/parkingStore'

// 대시보드는 호출을 따로 하지 않는다. 앱이 띄운 주기 갱신이 채워 주는
// 저장소를 그대로 읽는다. 화면마다 따로 부르면 같은 순간에 서로 다른
// 숫자를 보여 주는 화면이 나온다.
const store = useParkingStore()

const typeRows = computed(() => store.byType)
</script>

<template>
  <section v-if="!store.trustworthy && store.summary" class="warn-banner">
    확인 필요 {{ store.summary.uncertain }}면 — 카메라 상태를 점검할 것.
    잔여 면 수가 실제보다 적게 보일 수 있다.
  </section>

  <div class="kpi" v-if="store.summary">
    <div>
      <div class="label">잔여 주차 공간</div>
      <div class="value" :class="`level-${store.summary.level}`">
        {{ store.summary.free }}
      </div>
    </div>
    <div>
      <div class="label">전체 주차면</div>
      <div class="value">{{ store.summary.total }}</div>
    </div>
    <div>
      <div class="label">점유율</div>
      <div class="value">{{ Math.round(store.summary.rate * 100) }}%</div>
    </div>
    <div>
      <div class="label">혼잡도</div>
      <div class="value" :class="`level-${store.summary.level}`">
        {{ store.summary.levelLabel }}
      </div>
    </div>
  </div>

  <section class="card">
    <h2>층별 현황</h2>
    <div class="body floors">
      <FloorCard v-for="floor in store.floors" :key="floor.floorNo" :floor="floor" />
    </div>
  </section>

  <section class="card">
    <h2>주차면 종류별 잔여</h2>
    <div class="body">
      <table>
        <thead>
          <tr><th>종류</th><th>전체</th><th>잔여</th><th>상태</th></tr>
        </thead>
        <tbody>
          <tr v-for="row in typeRows" :key="row.type">
            <td>{{ row.typeLabel }}</td>
            <td class="num">{{ row.total }}</td>
            <td class="num">{{ row.free }}</td>
            <td>
              <!-- 전체가 남았어도 장애인 전용이 0면이면 그 이용자에게는
                   만차다. 종류별로 따로 보여 줘야 하는 이유다. -->
              <span class="badge" :class="row.free === 0 ? 'bad' : 'ok'">
                {{ row.free === 0 ? '만차' : '이용 가능' }}
              </span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<style scoped>
.warn-banner { background: #fef3c7; color: #92400e; padding: 10px 12px; border-radius: 6px; font-size: 13px; margin-bottom: 12px; }
.floors { display: flex; gap: 10px; }
.floors > * { flex: 1; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th { background: #f3f4f6; text-align: left; padding: 6px 8px; font-size: 12px; }
td { border-bottom: 1px solid #eceef1; padding: 6px 8px; }
td.num { text-align: right; }
</style>
