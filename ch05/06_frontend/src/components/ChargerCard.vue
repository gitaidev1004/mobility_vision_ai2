<script setup>
import { computed } from 'vue'
import VerdictBadge from './VerdictBadge.vue'
import DwellTimer from './DwellTimer.vue'

const props = defineProps({ charger: { type: Object, required: true } })

const STATE_CLASS = {
  AVAILABLE: 'ok',
  PREPARING: 'info',
  CHARGING: 'info',
  FINISHING: 'warn',
  FAULTED: 'bad',
}

const stateClass = computed(() => STATE_CLASS[props.charger.state] ?? 'gray')

// 응답이 오래된 충전기는 상태를 그대로 믿을 수 없다. 화면에 '몇 초 전
// 값'인지를 같이 띄워야 관리자가 판단할 수 있다.
const stale = computed(() => (props.charger.dataGapSeconds ?? 0) > 600)

const grace = computed(() => (props.charger.kind === '급속' ? 15 : 60))
</script>

<template>
  <div class="card bay" :class="{ stale }">
    <div class="hd">
      {{ charger.bayCode }}
      <span class="pill" :class="stateClass">{{ charger.stateLabel }}</span>
      <span class="kind">{{ charger.kind }}</span>
    </div>
    <div class="bd">
      <p class="plate">{{ charger.plateNumber ?? '—' }}</p>
      <p class="row">
        완료 후 <DwellTimer :minutes="charger.dwellMinutes" :grace-minutes="grace" />
      </p>
      <p class="row">충전량 {{ (charger.energyWh ?? 0).toLocaleString() }} Wh</p>
      <p class="row"><VerdictBadge :verdict="charger.verdict" /></p>
      <p v-if="stale" class="row warn">
        응답 {{ Math.floor(charger.dataGapSeconds / 60) }}분 전 — 상태 확인 필요
      </p>
    </div>
  </div>
</template>

<style scoped>
.bay { display: inline-block; width: 31%; margin-right: 1.5%; vertical-align: top; }
.bay.stale { border-color: #f0b429; }
.kind { float: right; font-size: 12px; color: #6b7280; font-weight: 400; }
.plate { font-size: 17px; font-weight: 700; margin-bottom: 6px; }
.row { font-size: 12px; color: #42474f; margin-bottom: 3px; }
.row.warn { color: #92400e; }
</style>
