<script setup>
import { computed } from 'vue'

// 판정값을 색으로 옮기는 자리를 한곳에 모았다. 화면마다 조건문을 쓰면
// 언젠가 UNKNOWN 을 빨강으로 칠하는 화면이 생기고, 관리자는 그것을
// 위반으로 읽는다.
const props = defineProps({ verdict: { type: String, default: null } })

const MAP = {
  NONE: { cls: 'gray', label: '해당 없음' },
  GRACE: { cls: 'info', label: '유예 중' },
  CANDIDATE: { cls: 'warn', label: '장기 점유 후보' },
  CONFIRMED: { cls: 'bad', label: '장기 점유 확정' },
  // UNKNOWN 은 경고색을 쓰지 않는다. 위반이 아니라 '모른다'이기 때문이다.
  UNKNOWN: { cls: 'gray', label: '확인 필요' },
}

const view = computed(() => MAP[props.verdict] ?? { cls: 'gray', label: '-' })
</script>

<template>
  <span class="pill" :class="view.cls">{{ view.label }}</span>
</template>
