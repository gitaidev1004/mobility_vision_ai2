<script setup>
import { onMounted, ref } from 'vue'

import FeeBreakdownPanel from '@/components/FeeBreakdownPanel.vue'
import StatusPill from '@/components/StatusPill.vue'
import parkingApi from '@/api/parkingApi'
import { useParkingStore } from '@/stores/parkingStore'

/**
 * 주차 세션 상세.
 *
 * 차량번호 수정이 이 화면의 핵심 기능이다. 수정 사유를 반드시 받는다.
 * 사유 없이 번호만 고치면, 나중에 "왜 이 번호로 바꿨나"를 설명할 수 없다.
 */
const props = defineProps({
  sessionId: { type: [String, Number], required: true },
})

const store = useParkingStore()

const session = ref(null)
const preview = ref(null)
const newPlate = ref('')
const reason = ref('')
const message = ref('')
const errorMessage = ref('')
const saving = ref(false)

async function load() {
  errorMessage.value = ''
  try {
    session.value = await parkingApi.detail(Number(props.sessionId))
    newPlate.value = session.value.plateNumber
    // 주차 중인 차량은 지금 나간다고 가정한 금액을 함께 보여 준다.
    if (session.value.status === 'OPEN') {
      preview.value = await parkingApi.preview(session.value.plateNumber)
    }
  } catch (error) {
    errorMessage.value = error.message
  }
}

async function correct() {
  if (!reason.value.trim()) {
    errorMessage.value = '수정 사유를 입력해야 합니다.'
    return
  }
  saving.value = true
  errorMessage.value = ''
  try {
    session.value = await store.correctPlate(
      Number(props.sessionId),
      newPlate.value,
      reason.value,
    )
    message.value = '차량번호를 수정했습니다.'
    reason.value = ''
  } catch (error) {
    errorMessage.value = error.message
  } finally {
    saving.value = false
  }
}

function at(value) {
  if (!value) return '—'
  return new Date(value).toLocaleString('ko-KR', {
    hour12: false,
    timeZone: 'Asia/Seoul',
  })
}

onMounted(load)
</script>

<template>
  <div class="wrap">
    <h1 class="title">주차 상세</h1>
    <p class="subtitle">세션 번호 {{ sessionId }}</p>

    <p v-if="errorMessage" class="alert err">{{ errorMessage }}</p>
    <p v-if="message" class="alert ok">{{ message }}</p>

    <div v-if="session" class="card">
      <div class="head">
        <span class="mono plate">{{ session.plateNumber }}</span>
        <StatusPill :value="session.status" />
        <StatusPill :value="session.paymentStatus" />
        <span v-if="session.plateCorrected" class="pill warn">번호 수정됨</span>
      </div>
      <div class="body">
        <table class="kv">
          <tr><th>입차 시각</th><td>{{ at(session.entryAt) }}</td></tr>
          <tr><th>출차 시각</th><td>{{ at(session.exitAt) }}</td></tr>
          <tr>
            <th>주차 시간</th>
            <td>{{ session.parkedMinutes ?? session.elapsedMinutes ?? 0 }}분</td>
          </tr>
          <tr><th>차종</th><td>{{ session.modelName ?? '미등록 차량' }}</td></tr>
          <tr v-if="session.memo"><th>메모</th><td>{{ session.memo }}</td></tr>
        </table>
      </div>
    </div>

    <div v-if="preview" class="card">
      <div class="head">지금 출차할 경우 예상 금액</div>
      <div class="body">
        <FeeBreakdownPanel :breakdown="preview" />
      </div>
    </div>

    <div class="card">
      <div class="head">차량번호 수정</div>
      <div class="body">
        <div class="form">
          <div>
            <label class="lab">차량번호</label>
            <input v-model="newPlate" class="field mono" />
          </div>
          <div class="grow">
            <label class="lab">수정 사유 (필수)</label>
            <input
              v-model="reason"
              class="field wide"
              placeholder="예: 야간 인식 오류 — 입구 녹화 확인"
            />
          </div>
          <button class="btn" :disabled="saving" @click="correct">
            {{ saving ? '저장 중…' : '수정' }}
          </button>
        </div>
        <p class="hint">
          수정한 번호와 사유는 기록으로 남는다. AI 인식 로그는 바뀌지 않으므로,
          나중에 원래 무엇으로 읽었는지도 함께 확인할 수 있다.
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.plate { font-size: 18px; margin-right: 8px; }
.pill { margin-left: 4px; }
.kv { width: 100%; border-collapse: collapse; }
.kv th { width: 22%; text-align: left; background: #f3f4f6; border: 1px solid #e3e6ea; padding: 7px 10px; font-size: 12px; }
.kv td { border: 1px solid #e3e6ea; padding: 7px 10px; font-size: 13px; }
.form { display: flex; gap: 10px; align-items: flex-end; }
.grow { flex: 1; }
.wide { width: 100%; }
.hint { font-size: 12px; color: #6b7280; margin-top: 10px; }
</style>
