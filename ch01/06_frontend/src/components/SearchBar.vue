<script setup>
import { ref, watch } from 'vue'

/**
 * 재사용 가능한 검색 입력 컴포넌트.
 *
 * 부모가 v-model 로 값을 주고받고, 검색 버튼을 누르거나 엔터를 치면
 * search 이벤트를 올려 보낸다. 이 패턴은 모든 목록 화면에서 그대로 쓴다.
 */
const props = defineProps({
  modelValue: { type: String, default: '' },
  placeholder: { type: String, default: '검색어를 입력하세요' },
  loading: { type: Boolean, default: false },
})

const emit = defineEmits(['update:modelValue', 'search'])

const text = ref(props.modelValue)

// 부모가 값을 바꾸면 입력창도 따라 바뀐다.
watch(
  () => props.modelValue,
  (value) => {
    text.value = value
  },
)

function submit() {
  emit('update:modelValue', text.value.trim())
  emit('search', text.value.trim())
}

function reset() {
  text.value = ''
  emit('update:modelValue', '')
  emit('search', '')
}
</script>

<template>
  <div class="search-bar">
    <input
      v-model="text"
      :placeholder="placeholder"
      @keyup.enter="submit"
    />
    <button class="primary" :disabled="loading" @click="submit">검색</button>
    <button :disabled="loading" @click="reset">초기화</button>
  </div>
</template>

<style scoped>
.search-bar {
  display: flex;
  gap: 8px;
  align-items: center;
}

.search-bar input {
  max-width: 320px;
}
</style>
