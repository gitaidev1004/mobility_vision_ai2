<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

import StatusPill from '@/components/StatusPill.vue'
import visitApi from '@/api/visitApi'
import { useAuthStore } from '@/stores/authStore'

// 예약 상세. 입차 결과와 반려 사유를 함께 보여 준다.
const props = defineProps({ visitId: { type: String, required: true } })

const auth = useAuthStore()
const router = useRouter()
const visit = ref(null)
const audits = ref([])
const errorMessage = ref('')

onMounted(load)

async function load() {
  errorMessage.value = ''
  try {
    visit.value = await visitApi.get(props.visitId)
    // 감사 로그는 관리사무소만 볼 수 있다. 입주민 화면에서 부르면
    // 403 이 떠 화면 전체가 오류로 보이므로 아예 부르지 않는다.
    if (auth.isStaff) {
      audits.value = await visitApi.auditOf(props.visitId)
    }
  } catch (error) {
    errorMessage.value = error.message
  }
}

async function handleCancel() {
  if (!window.confirm('예약을 취소할까요?')) return
  try {
    await visitApi.cancel(props.visitId)
    await load()
  } catch (error) {
    errorMessage.value = error.message
  }
}

function formatTime(value) {
  return value ? new Date(value).toLocaleString('ko-KR') : '-'
}
</script>

<template>
  <section v-if="errorMessage" class="card">
    <p class="message error">{{ errorMessage }}</p>
    <button type="button" @click="router.back()">뒤로</button>
  </section>

  <section v-else-if="visit" class="card">
    <h2>
      <span class="mono">{{ visit.plateNumber }}</span>
      <StatusPill :value="visit.status" :label="visit.statusLabel" />
    </h2>

    <table class="kv">
      <tbody>
        <tr><th>방문자</th><td>{{ visit.visitorName ?? '-' }}</td></tr>
        <tr><th>방문 목적</th><td>{{ visit.purpose ?? '-' }}</td></tr>
        <tr><th>방문 예정</th>
            <td>{{ formatTime(visit.visitFrom) }} ~ {{ formatTime(visit.visitTo) }}</td></tr>
        <tr><th>승인 시각</th><td>{{ formatTime(visit.approvedAt) }}</td></tr>
        <tr v-if="visit.rejectReason">
          <th>반려 사유</th><td class="bad">{{ visit.rejectReason }}</td></tr>
        <tr><th>입차</th>
            <td>
              {{ formatTime(visit.enteredAt) }}
              <StatusPill
                v-if="visit.entryVerdict"
                :value="visit.entryVerdict"
                :label="visit.entryVerdictLabel"
              />
            </td></tr>
        <tr><th>출차</th><td>{{ formatTime(visit.exitedAt) }}</td></tr>
      </tbody>
    </table>

    <button
      v-if="['REQUESTED', 'APPROVED'].includes(visit.status)"
      type="button"
      class="danger"
      @click="handleCancel"
    >
      예약 취소
    </button>
  </section>

  <section v-if="auth.isStaff && audits.length" class="card">
    <h3>변경 내역</h3>
    <ul class="plain">
      <li v-for="log in audits" :key="log.auditId">
        <span class="muted">{{ formatTime(log.createdAt) }}</span>
        <strong>{{ log.actionLabel }}</strong>
        <span class="mono">{{ log.beforeValue ?? '-' }} → {{ log.afterValue ?? '-' }}</span>
        <span v-if="log.note" class="muted">{{ log.note }}</span>
      </li>
    </ul>
  </section>
</template>
