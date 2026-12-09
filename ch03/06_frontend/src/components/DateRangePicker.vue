<script setup>
// 기간 검색에 쓰는 두 칸짜리 날짜 입력.
import { computed } from 'vue'

const props = defineProps({
  from: { type: String, default: '' },
  to: { type: String, default: '' },
})
const emit = defineEmits(['update:from', 'update:to', 'search'])

// 시작이 종료보다 뒤면 검색 버튼을 막는다. 서버도 막지만, 눌러 보고
// 오류를 받는 것보다 누르기 전에 아는 편이 낫다.
const invalid = computed(
  () => Boolean(props.from && props.to && props.from > props.to))
</script>

<template>
  <div class="range">
    <input
      type="date"
      :value="from"
      @input="emit('update:from', $event.target.value)"
    />
    <span class="tilde">~</span>
    <input
      type="date"
      :value="to"
      @input="emit('update:to', $event.target.value)"
    />
    <button type="button" :disabled="invalid" @click="emit('search')">조회</button>
    <p v-if="invalid" class="message error">시작일이 종료일보다 뒤입니다.</p>
  </div>
</template>
