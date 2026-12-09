<script setup>
import { computed, ref } from 'vue'

import recognitionApi from '@/api/recognitionApi'

/**
 * AI 번호판 인식 화면.
 *
 * 1장에서 만든 모든 조각이 여기서 한 줄로 이어진다.
 *   파일 선택 -> 업무 서버 업로드 -> AI 서버 추론 -> 결과 표시
 */
const file = ref(null)
const previewUrl = ref('')
const cameraId = ref('CAM-ENTRY-01')
const eventType = ref('ENTRY')
const progress = ref(0)
const loading = ref(false)
const errorMessage = ref('')
const result = ref(null)

const decisionClass = computed(() => {
  if (!result.value) return ''
  return result.value.decision.toLowerCase()
})

function onFileChange(event) {
  const selected = event.target.files?.[0] ?? null
  file.value = selected
  result.value = null
  errorMessage.value = ''

  // 선택한 이미지를 화면에서 바로 미리 본다.
  if (previewUrl.value) {
    URL.revokeObjectURL(previewUrl.value)
  }
  previewUrl.value = selected ? URL.createObjectURL(selected) : ''
}

async function recognize() {
  if (!file.value) {
    errorMessage.value = '먼저 차량 이미지를 선택해 주세요.'
    return
  }
  loading.value = true
  progress.value = 0
  errorMessage.value = ''
  try {
    const { data } = await recognitionApi.recognize(
      file.value,
      { cameraId: cameraId.value, eventType: eventType.value },
      (percent) => {
        progress.value = percent
      },
    )
    result.value = data
  } catch (error) {
    errorMessage.value = error.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="card">
    <h2>AI 번호판 인식</h2>

    <div class="field">
      <label>차량 이미지</label>
      <input type="file" accept="image/jpeg,image/png" @change="onFileChange" />
    </div>

    <div class="row">
      <div class="field">
        <label>카메라</label>
        <select v-model="cameraId">
          <option value="CAM-ENTRY-01">입구 카메라 1</option>
          <option value="CAM-EXIT-01">출구 카메라 1</option>
        </select>
      </div>
      <div class="field">
        <label>이벤트 구분</label>
        <select v-model="eventType">
          <option value="ENTRY">입차</option>
          <option value="EXIT">출차</option>
        </select>
      </div>
    </div>

    <button class="primary" :disabled="loading || !file" @click="recognize">
      {{ loading ? `인식 중… ${progress}%` : '인식 요청' }}
    </button>

    <p v-if="errorMessage" class="message error" style="margin-top: 12px">
      {{ errorMessage }}
    </p>
  </section>

  <section v-if="previewUrl" class="card">
    <h2>업로드한 이미지</h2>
    <img :src="previewUrl" alt="업로드한 차량 이미지" class="preview" />
  </section>

  <section v-if="result" class="card">
    <h2>인식 결과</h2>

    <div class="grid">
      <div class="stat">
        <div class="label">차량번호</div>
        <div class="value">{{ result.plateNumber || '미판독' }}</div>
      </div>
      <div class="stat">
        <div class="label">처리 구분</div>
        <div class="value">
          <span class="badge" :class="decisionClass">{{ result.decisionLabel }}</span>
        </div>
      </div>
      <div class="stat">
        <div class="label">등록 차량</div>
        <div class="value">{{ result.registeredVehicle ? '예' : '아니오' }}</div>
      </div>
      <div class="stat">
        <div class="label">소요 시간</div>
        <div class="value">{{ result.elapsedMs.toFixed(0) }} ms</div>
      </div>
    </div>

    <table style="margin-top: 12px">
      <tbody>
        <tr>
          <th>OCR 원본</th>
          <td>{{ result.rawText || '-' }}</td>
        </tr>
        <tr>
          <th>탐지 신뢰도</th>
          <td>{{ (result.detectConfidence * 100).toFixed(1) }} %</td>
        </tr>
        <tr>
          <th>인식 신뢰도</th>
          <td>{{ (result.ocrConfidence * 100).toFixed(1) }} %</td>
        </tr>
        <tr>
          <th>판단 사유</th>
          <td>{{ result.reason }}</td>
        </tr>
        <tr>
          <th>소유자</th>
          <td>{{ result.ownerName ?? '등록되지 않음' }}</td>
        </tr>
        <tr>
          <th>저장 이미지</th>
          <td class="muted">{{ result.imagePath ?? '-' }}</td>
        </tr>
      </tbody>
    </table>
  </section>
</template>

<style scoped>
.row {
  display: flex;
  gap: 12px;
}

.row .field {
  flex: 1;
}

.preview {
  max-width: 100%;
  border: 1px solid var(--color-border);
  border-radius: var(--radius);
}
</style>
