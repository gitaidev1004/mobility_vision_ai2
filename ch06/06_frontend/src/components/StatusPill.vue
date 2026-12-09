<script setup>
import { computed } from 'vue'

const props = defineProps({
  status: { type: String, required: true },
  label: { type: String, default: '' },
})

// 상태 이름과 색을 한곳에서만 정한다. 화면마다 다른 색을 쓰면 담당자가
// 색으로 상태를 읽는 습관을 들이지 못한다.
const TONE = {
  RESERVED: 'info', PICKED_UP: 'warn', RETURNED: 'gray',
  CLOSED: 'ok', CANCELLED: 'gray',
  EXACT: 'ok', LIKELY: 'warn', MISMATCH: 'bad', UNREADABLE: 'bad',
  PENDING: 'warn', APPROVED: 'ok', REJECTED: 'bad',
}
const KOREAN = {
  RESERVED: '예약', PICKED_UP: '대여 중', RETURNED: '반납', CLOSED: '종료',
  CANCELLED: '취소', EXACT: '일치', LIKELY: '확인 필요', MISMATCH: '불일치',
  UNREADABLE: '판독 불가', PENDING: '확인 대기', APPROVED: '확인 완료',
  REJECTED: '불일치 확정',
}

const tone = computed(() => TONE[props.status] ?? 'gray')
const text = computed(() => props.label || KOREAN[props.status] || props.status)
</script>

<template>
  <span class="pill" :class="tone">{{ text }}</span>
</template>
