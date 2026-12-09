<script setup>
import { computed } from 'vue'

/**
 * 충전 완료 후 경과 시간.
 *
 * 서버가 준 분 단위 값을 그대로 쓰고 브라우저에서 다시 세지 않는다.
 * 브라우저 시계는 틀어져 있을 수 있고, 관리자 PC 의 시계가 10분 느리면
 * 화면의 체류 시간이 과태료 근거와 어긋난다. 판정에 쓰이는 숫자는
 * 언제나 서버가 센 것이어야 한다.
 */
const props = defineProps({
  minutes: { type: Number, default: null },
  graceMinutes: { type: Number, default: 15 },
})

const text = computed(() => {
  if (props.minutes === null || props.minutes === undefined) return '-'
  const h = Math.floor(props.minutes / 60)
  const m = props.minutes % 60
  return h > 0 ? `${h}시간 ${m}분` : `${m}분`
})

const over = computed(
  () => props.minutes !== null && props.minutes > props.graceMinutes
)
</script>

<template>
  <span :class="{ over }">{{ text }}</span>
  <small v-if="over"> (허용 {{ graceMinutes }}분 초과)</small>
</template>

<style scoped>
.over { color: #b42318; font-weight: 700; }
small { color: #6b7280; }
</style>
