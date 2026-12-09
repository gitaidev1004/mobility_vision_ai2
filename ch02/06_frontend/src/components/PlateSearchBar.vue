<script setup>
import { ref } from 'vue'

/**
 * 차량번호 검색 입력.
 *
 * 입력값을 그대로 보내지 않고 화면에서 먼저 정규화한다. 운영자는 '12가 3456'
 * 처럼 띄어 쓰거나 '서울12가3456' 처럼 지역명을 붙여 입력한다. 서버도 다시
 * 정규화하지만, 화면에서 걸러 두면 결과가 없을 때 "검색어가 잘못됐나"
 * 하고 헤매는 일이 줄어든다.
 */
const emit = defineEmits(['search'])
defineProps({
  placeholder: { type: String, default: '차량번호 (예: 12가3456)' },
  loading: { type: Boolean, default: false },
})

const keyword = ref('')

function normalize(raw) {
  return raw.replace(/[\s\-_.]/g, '')
}

function submit() {
  const value = normalize(keyword.value)
  if (!value) return
  emit('search', value)
}

function clear() {
  keyword.value = ''
  emit('search', '')
}
</script>

<template>
  <div class="bar">
    <input
      v-model="keyword"
      class="field"
      :placeholder="placeholder"
      @keyup.enter="submit"
    />
    <button class="btn" :disabled="loading" @click="submit">검색</button>
    <button class="btn sec" @click="clear">초기화</button>
  </div>
</template>

<style scoped>
.bar { display: flex; gap: 8px; align-items: center; margin-bottom: 12px; }
.field { width: 220px; }
</style>
