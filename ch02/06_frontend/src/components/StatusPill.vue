<script setup>
import { computed } from 'vue'

/**
 * 상태 값을 색깔 배지로 보여 준다.
 *
 * 색을 화면마다 따로 정하면 같은 'UNPAID' 가 어떤 화면에서는 빨강,
 * 어떤 화면에서는 회색이 된다. 매핑을 한곳에 모아 둔다.
 */
const props = defineProps({
  value: { type: String, required: true },
})

const MAP = {
  OPEN: { label: '주차 중', tone: 'info' },
  CLOSED: { label: '출차', tone: 'gray' },
  CANCELLED: { label: '취소', tone: 'bad' },
  UNPAID: { label: '미정산', tone: 'bad' },
  PAID: { label: '정산 완료', tone: 'ok' },
  EXEMPTED: { label: '면제', tone: 'info' },
  FAILED: { label: '결제 실패', tone: 'bad' },
  AUTO: { label: '자동', tone: 'ok' },
  REVIEW: { label: '확인', tone: 'warn' },
  RETAKE: { label: '재촬영', tone: 'bad' },
}

const view = computed(
  () => MAP[props.value] ?? { label: props.value, tone: 'gray' },
)
</script>

<template>
  <span :class="['pill', view.tone]">{{ view.label }}</span>
</template>
