<script setup>
import { onMounted, ref } from 'vue'

import occupancyApi from '@/api/occupancyApi'
import { useParkingStore } from '@/stores/parkingStore'

/**
 * 점유 데이터와 입출차 데이터의 불일치 점검 화면(4.6 (10)).
 *
 * 이 화면의 목적은 차이를 **지우는 것이 아니라 보여 주는 것**이다. 버튼
 * 이름이 '보정'이 아니라 '지금 대조'인 이유가 거기 있다. 한쪽을 다른 쪽에
 * 맞춰 덮으면 화면은 깨끗해지지만 카메라가 고장 났다는 사실도 지워진다.
 */
const store = useParkingStore()
const result = ref(null)
const suspects = ref([])
const checking = ref(false)

async function check() {
  checking.value = true
  try {
    result.value = await occupancyApi.checkMismatch(store.lotId)
    suspects.value = await occupancyApi.suspects(store.lotId)
  } finally {
    checking.value = false
  }
}

onMounted(check)
</script>

<template>
  <section class="card">
    <h2>면 집계와 입출차 집계 대조</h2>
    <div class="body">
      <button @click="check" :disabled="checking">지금 대조</button>

      <div v-if="result" class="result">
        <div class="kpi">
          <div>
            <div class="label">면 상태로 센 점유</div>
            <div class="value">{{ result.slotBased }}</div>
          </div>
          <div>
            <div class="label">입출차 기록으로 센 재차</div>
            <div class="value">{{ result.eventBased }}</div>
          </div>
          <div>
            <div class="label">차이</div>
            <div class="value" :class="result.delta === 0 ? '' : 'level-FULL'">
              {{ result.delta > 0 ? '+' : '' }}{{ result.delta }}
            </div>
          </div>
        </div>
        <p class="cause">
          <span class="badge warn">{{ result.cause }}</span>
          {{ result.causeLabel }}
        </p>
      </div>

      <p v-else class="ok-note">
        면 집계와 입출차 집계가 허용 범위(±2) 안이다. 두 숫자는 다른 방법으로
        센 값이므로 늘 1~2 는 흔들린다.
      </p>
    </div>
  </section>

  <section class="card" v-if="suspects.length">
    <h2>유력한 범인 — 점유인데 번호 미확보 {{ suspects.length }}면</h2>
    <div class="body">
      <table>
        <thead>
          <tr><th>주차면</th><th>층</th><th>IoA</th><th>이 상태가 된 시각</th></tr>
        </thead>
        <tbody>
          <tr v-for="row in suspects" :key="row.slotId">
            <td>{{ row.slotId }}</td>
            <td>{{ row.floorNo }}</td>
            <td class="num">{{ row.lastIoa }}</td>
            <td>{{ row.sinceAt }}</td>
          </tr>
        </tbody>
      </table>
      <p class="note">
        IoA 가 높은데 번호가 없다면 차는 분명히 있다. 앞 차에 번호판이 가렸거나
        후면 주차다. 잔여 공간 안내는 여전히 정확하다.
      </p>
    </div>
  </section>
</template>

<style scoped>
.result { margin-top: 12px; }
.cause { font-size: 13px; margin-top: 8px; }
.ok-note { font-size: 13px; color: #6b7280; margin-top: 10px; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th { background: #f3f4f6; text-align: left; padding: 6px 8px; font-size: 12px; }
td { border-bottom: 1px solid #eceef1; padding: 5px 8px; }
td.num { text-align: right; }
.note { font-size: 12px; color: #6b7280; margin-top: 10px; }
</style>
