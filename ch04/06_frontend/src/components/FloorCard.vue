<script setup>
import { RouterLink } from 'vue-router'

import CongestionBar from './CongestionBar.vue'

/**
 * 층 하나를 요약한 카드(4.6 (2)).
 *
 * 가장 큰 글자가 '잔여 면 수'다. 점유율이 아니다. 이용자가 결정을 내리는
 * 데 쓰는 값은 "몇 자리 남았나" 하나이고, 점유율 87%는 그 자체로는 아무
 * 행동도 유도하지 못한다. 점유율은 작게 아래에 둔다.
 */
defineProps({
  floor: { type: Object, required: true },
})
</script>

<template>
  <RouterLink class="floor-card" :to="`/floors/${floor.floorNo}`">
    <div class="head">
      <span class="label">{{ floor.floorLabel }}</span>
      <span class="badge" :class="floor.level === 'FULL' ? 'bad' : floor.level === 'BUSY' ? 'warn' : 'ok'">
        {{ floor.levelLabel }}
      </span>
    </div>
    <div class="free" :class="`level-${floor.level}`">
      {{ floor.free }}<small>면</small>
    </div>
    <CongestionBar
      :rate="floor.rate"
      :level="floor.level"
      :uncertain="floor.uncertain"
      :total="floor.total"
    />
    <div class="meta">
      전체 {{ floor.total }}면 · 점유 {{ floor.occupied }}
      <span v-if="floor.uncertain > 0" class="unc">
        · 확인 필요 {{ floor.uncertain }}
      </span>
    </div>
  </RouterLink>
</template>

<style scoped>
.floor-card {
  display: block;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 8px;
  padding: 12px;
  text-decoration: none;
  color: inherit;
}
.head { display: flex; justify-content: space-between; align-items: center; }
.label { font-size: 16px; font-weight: 700; }
.free { font-size: 36px; font-weight: 800; margin: 6px 0 8px; }
.free small { font-size: 14px; font-weight: 600; margin-left: 2px; }
.meta { font-size: 11px; color: var(--muted); margin-top: 6px; }
.unc { color: #92400e; }
</style>
