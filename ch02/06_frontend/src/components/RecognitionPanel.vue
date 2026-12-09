<script setup>
import { ref } from 'vue'

import recognitionApi from '@/api/recognitionApi'
import StatusPill from './StatusPill.vue'

/**
 * AI 번호판 인식 결과와 원본 이미지를 함께 보여 주는 패널.
 *
 * 이 화면에서 가장 중요한 것은 '읽은 번호'가 아니라 '그렇게 읽은 근거'다.
 * 번호만 보여 주면 운영자는 맞는지 틀리는지 판단할 수 없다. 원본 이미지와
 * 탐지 사각형, 두 신뢰도를 함께 놓아야 눈으로 대조할 수 있다.
 */
const emit = defineEmits(['recognized'])
defineProps({
  eventType: { type: String, default: 'ENTRY' },
})

const file = ref(null)
const previewUrl = ref('')
const result = ref(null)
const loading = ref(false)
const errorMessage = ref('')

function onFileChange(event) {
  const selected = event.target.files?.[0]
  if (!selected) return
  file.value = selected
  // 업로드 전에도 사진을 볼 수 있게 한다. 잘못된 파일을 고른 것을 바로 안다.
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = URL.createObjectURL(selected)
  result.value = null
}

async function analyze(eventType) {
  if (!file.value) {
    errorMessage.value = '이미지를 먼저 선택하십시오.'
    return
  }
  loading.value = true
  errorMessage.value = ''
  try {
    result.value =
      eventType === 'EXIT'
        ? await recognitionApi.analyzeExit(file.value)
        : await recognitionApi.analyzeEntry(file.value)
    emit('recognized', result.value)
  } catch (error) {
    errorMessage.value = error.message
    result.value = null
  } finally {
    loading.value = false
  }
}

function percent(value) {
  return `${Math.round((value ?? 0) * 100)}%`
}
</script>

<template>
  <div class="panel">
    <div class="controls">
      <input type="file" accept="image/*" @change="onFileChange" />
      <button class="btn" :disabled="loading" @click="analyze(eventType)">
        {{ loading ? '분석 중…' : '번호판 인식' }}
      </button>
    </div>

    <p v-if="errorMessage" class="alert err">{{ errorMessage }}</p>

    <div class="split">
      <div class="image">
        <img v-if="previewUrl" :src="previewUrl" alt="입력 이미지" />
        <div v-else class="placeholder">이미지를 선택하십시오</div>
      </div>

      <div class="result">
        <template v-if="result">
          <div class="plate mono">{{ result.plate_number || '판독 실패' }}</div>
          <div class="decision">
            <StatusPill :value="result.decision" />
            <span class="reason">{{ result.reason }}</span>
          </div>
          <table class="kv">
            <tr>
              <th>탐지 신뢰도</th>
              <td>{{ percent(result.detect_confidence) }}</td>
            </tr>
            <tr>
              <th>인식 신뢰도</th>
              <td>{{ percent(result.ocr_confidence) }}</td>
            </tr>
            <tr>
              <th>종합 점수</th>
              <td>{{ percent(result.score) }} (두 신뢰도의 곱)</td>
            </tr>
            <tr>
              <th>소요 시간</th>
              <td>{{ result.elapsed_ms }}ms</td>
            </tr>
            <tr v-if="result.alternatives?.length">
              <th>대체 후보</th>
              <td class="mono">{{ result.alternatives.join(', ') }}</td>
            </tr>
          </table>
        </template>
        <p v-else class="placeholder">인식 결과가 여기에 표시됩니다.</p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.panel { background: #fff; border: 1px solid #dfe3e8; border-radius: 8px; padding: 12px; }
.controls { display: flex; gap: 10px; align-items: center; margin-bottom: 10px; }
.split { display: flex; gap: 14px; }
.image, .result { flex: 1; }
.image img { width: 100%; border-radius: 6px; border: 1px solid #e3e6ea; }
.placeholder { color: #9ca3af; font-size: 13px; text-align: center; padding: 40px 0; border: 1px dashed #d1d5db; border-radius: 6px; }
.plate { font-size: 26px; font-weight: 700; letter-spacing: 1px; }
.decision { margin: 6px 0 10px; }
.reason { font-size: 12px; color: #6b7280; margin-left: 6px; }
.kv { width: 100%; border-collapse: collapse; }
.kv th { width: 38%; text-align: left; background: #f3f4f6; border: 1px solid #e3e6ea; padding: 5px 8px; font-size: 12px; }
.kv td { border: 1px solid #e3e6ea; padding: 5px 8px; font-size: 13px; }
</style>
