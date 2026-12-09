<script setup>
import { ref, onMounted } from 'vue'

import { handoverApi, verifyApi } from '@/api/handoverApi'
import { contractApi } from '@/api/rentalApi'
import StatusPill from '@/components/StatusPill.vue'

const props = defineProps({ contractNo: { type: String, required: true } })

const events = ref([])
const verifications = ref([])
const confirmation = ref(null)

/**
 * 이력 화면은 세 가지를 한 번에 보여 준다.
 *
 * 인수·반납 이벤트, 그때 걸린 확인 요청, 그리고 확인서다. 셋을 다른 화면에
 * 나눠 두면 분쟁이 생겼을 때 담당자가 세 화면을 오가며 설명해야 한다.
 */
onMounted(async () => {
  const [a, b] = await Promise.all([
    handoverApi.history(props.contractNo),
    verifyApi.historyOf(props.contractNo),
  ])
  events.value = a.data
  verifications.value = b.data
  try {
    const { data } = await contractApi.confirmation(props.contractNo)
    confirmation.value = data
  } catch {
    // 반납 점검 전에는 확인서를 만들 수 없다. 이력만 보여 준다.
  }
})
</script>

<template>
  <div class="wrap">
    <h1 class="title">인수·반납 이력</h1>
    <p class="sub">{{ contractNo }}</p>

    <div class="card">
      <div class="hd">이벤트</div>
      <div class="bd">
        <table class="grid">
          <tr><th>구분</th><th>시각</th><th>판정</th><th>인식 번호</th>
              <th>탐지</th><th>인식</th><th>담당자</th></tr>
          <tr v-for="(event, index) in events" :key="index">
            <td>{{ event.handoverType }}</td>
            <td class="mono">{{ event.occurredAt?.slice(0, 19) }}</td>
            <td>
              <StatusPill :status="event.verdict" />
              <span v-if="event.manualApproved" class="pill info">담당자 확인</span>
            </td>
            <td class="mono">{{ event.recognizedPlate }}</td>
            <td class="mono">{{ event.detectConfidence?.toFixed(3) }}</td>
            <td class="mono">{{ event.ocrConfidence?.toFixed(3) }}</td>
            <td>{{ event.operator }}</td>
          </tr>
        </table>
      </div>
    </div>

    <div class="card" v-if="verifications.length">
      <div class="hd">확인 요청 이력</div>
      <div class="bd">
        <table class="grid">
          <tr><th>차이</th><th>상태</th><th>처리자</th><th>판단 근거</th></tr>
          <tr v-for="item in verifications" :key="item.id">
            <td>{{ item.diffSummary }}</td>
            <td><StatusPill :status="item.status" :label="item.statusLabel" /></td>
            <td>{{ item.decidedBy ?? '-' }}</td>
            <td>{{ item.decisionNote ?? '-' }}</td>
          </tr>
        </table>
      </div>
    </div>

    <div class="card" v-if="confirmation">
      <div class="hd">
        인수·반납 확인서
        <span v-if="confirmation.signatureRequired" class="pill bad">서명 필요</span>
      </div>
      <div class="bd">
        <table class="grid">
          <tr><th>주행거리</th>
              <td class="mono">
                {{ confirmation.pickupOdometer?.toLocaleString() }}km →
                {{ confirmation.returnOdometer?.toLocaleString() }}km
                ({{ confirmation.drivenKm?.toLocaleString() }}km)
              </td></tr>
          <tr><th>연료</th>
              <td>{{ confirmation.pickupFuel }}% → {{ confirmation.returnFuel }}%</td></tr>
          <tr><th>연체</th><td>{{ confirmation.overdueMinutes }}분</td></tr>
        </table>
        <ul class="notes">
          <li v-for="(damage, i) in confirmation.newDamages" :key="`d${i}`" class="bad">
            {{ damage }}
          </li>
          <li v-for="(notice, i) in confirmation.notices" :key="`n${i}`">{{ notice }}</li>
        </ul>
      </div>
    </div>
  </div>
</template>

<style scoped>
.notes { margin: 10px 0 0 18px; font-size: 13px; }
.notes li.bad { color: var(--red); font-weight: 700; }
</style>
