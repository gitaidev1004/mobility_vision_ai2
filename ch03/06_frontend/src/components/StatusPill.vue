<script setup>
// 예약 상태와 입차 판정을 같은 모양의 배지로 보여 준다.
import { computed } from 'vue'

const props = defineProps({
  value: { type: String, default: '' },
  label: { type: String, default: '' },
})

const TONE = {
  REQUESTED: 'warn',
  APPROVED: 'ok',
  REJECTED: 'bad',
  CANCELLED: 'gray',
  ENTERED: 'info',
  COMPLETED: 'gray',
  EXPIRED: 'gray',
  ON_TIME: 'ok',
  EARLY: 'info',
  LATE: 'warn',
  OUT_OF_WINDOW: 'bad',
  OVERSTAY: 'bad',
  UNREGISTERED: 'bad',
  SIMILAR_PLATE: 'warn',
  LOW_CONFIDENCE: 'warn',
}

const tone = computed(() => TONE[props.value] ?? 'gray')
const text = computed(() => props.label || props.value)
</script>

<template>
  <span class="pill" :class="tone">{{ text }}</span>
</template>
