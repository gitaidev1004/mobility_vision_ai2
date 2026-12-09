<script setup>
import { onMounted, ref } from 'vue'

import StatusPill from '@/components/StatusPill.vue'
import { useAlertStore } from '@/stores/alertStore'

// 미등록 차량 알림과 번호 확인 화면.
const store = useAlertStore()
const message = ref('')
const manualPlate = ref({})

onMounted(() => store.fetchAlerts())

async function resolve(alert) {
  const note = window.prompt('확인 내용을 적어 주세요.', '경비실 확인 완료')
  if (note === null) return
  await store.resolve(alert.alertId, note)
  message.value = `${alert.plateNumber} 알림을 확인 처리했습니다.`
}

/**
 * 유사 후보를 눌러 번호를 확정한다.
 *
 * 관리자가 번호를 손으로 다시 치게 하면 오타가 난다. 인식 결과가
 * 올려 준 후보를 그대로 누르면 한 번의 클릭으로 끝나고, 그 번호는
 * 이미 등록·예약 목록에 있는 값이라 반드시 맞는다.
 */
async function confirm(alert, plateNumber) {
  const value = plateNumber ?? manualPlate.value[alert.alertId]
  if (!value) return
  const result = await store.confirmPlate(alert, value.replace(/[\s-]/g, ''))
  message.value = `${value} → ${result.visitClass} (${result.reason})`
}

function formatTime(value) {
  return new Date(value).toLocaleString('ko-KR')
}
</script>

<template>
  <section class="card">
    <h2>미등록 차량 알림</h2>
    <p class="muted">미처리 {{ store.openCount }}건</p>
    <p v-if="message" class="message info">{{ message }}</p>
    <p v-if="store.errorMessage" class="message error">{{ store.errorMessage }}</p>
  </section>

  <section
    v-for="alert in store.alerts"
    :key="alert.alertId"
    class="card alert"
  >
    <div class="alert-head">
      <StatusPill :value="alert.alertType" :label="alert.alertLabel" />
      <span class="mono big">{{ alert.plateNumber ?? '(인식 실패)' }}</span>
      <span class="muted">{{ alert.gateCode }} · {{ formatTime(alert.createdAt) }}</span>
    </div>

    <p>{{ alert.message }}</p>
    <p class="muted">
      탐지 {{ alert.detectConfidence ?? '-' }} · 인식 {{ alert.ocrConfidence ?? '-' }}
    </p>

    <div v-if="alert.candidates.length" class="candidates">
      <span class="muted">유사 후보:</span>
      <button
        v-for="plate in alert.candidates"
        :key="plate"
        type="button"
        class="sec mono"
        @click="confirm(alert, plate)"
      >
        {{ plate }}
      </button>
    </div>

    <div class="inline">
      <input
        v-model.trim="manualPlate[alert.alertId]"
        placeholder="번호 직접 입력"
        class="mono"
      />
      <button type="button" @click="confirm(alert, null)">번호 확정</button>
      <button type="button" class="sec" @click="resolve(alert)">확인 처리</button>
    </div>
  </section>

  <section v-if="!store.alerts.length && !store.loading" class="card center">
    <p class="muted">확인이 필요한 알림이 없습니다.</p>
  </section>
</template>
