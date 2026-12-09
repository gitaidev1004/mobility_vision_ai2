<script setup>
import { computed } from 'vue'

import { useParkingStore } from '@/stores/parkingStore'

/**
 * 이용자용 안내 페이지(4.6 (9)).
 *
 * 운영자 화면의 축소판으로 만들지 않았다. 운전대를 잡은 사람이 입구
 * 모니터를 보는 시간은 2~3초이고, 그 사이에 얻어야 하는 정보는 "어디로
 * 가야 하나" 하나다. 점유율·보류 면 수·불일치 건수는 전부 뺐다.
 *
 * 글자를 크게 한 것도 설계다. 입구 모니터는 3~5m 떨어져 차 안에서 본다.
 */
const store = useParkingStore()

const floor = computed(() => store.recommendedFloor)

const headline = computed(() => {
  if (!store.summary) return '확인 중'
  if (store.stale) return '정보 갱신 중'
  if (store.summary.free === 0) return '만차'
  return `${store.summary.free}`
})
</script>

<template>
  <div class="guide card">
    <!-- 데이터가 멈췄으면 숫자를 크게 띄우지 않는다. 믿게 만든 채로
         틀리는 것이 가장 나쁘다. -->
    <template v-if="store.stale">
      <div class="floor">잠시 후 다시 안내합니다</div>
      <p class="hint">마지막 확인 {{ store.ageLabel }}</p>
    </template>

    <template v-else-if="store.summary && store.summary.free > 0">
      <p class="hint">주차 가능</p>
      <div class="big level-SMOOTH">{{ headline }}<small>면</small></div>
      <div v-if="floor" class="floor">{{ floor.floorLabel }} 으로 안내합니다</div>
      <p class="hint">
        {{ floor ? `${floor.floorLabel} 잔여 ${floor.free}면` : '' }}
      </p>
    </template>

    <template v-else>
      <div class="big level-FULL">만차</div>
      <p class="hint">잠시만 기다려 주세요</p>
    </template>

    <div class="types" v-if="store.byType.length">
      <span v-for="row in store.byType" :key="row.type" class="chip">
        {{ row.typeLabel }} {{ row.free }}면
      </span>
    </div>
  </div>
</template>

<style scoped>
.big small { font-size: 28px; margin-left: 6px; }
.types { margin-top: 20px; display: flex; gap: 10px; justify-content: center; }
.chip { background: #eef0f3; border-radius: 16px; padding: 6px 16px; font-size: 16px; }
</style>
