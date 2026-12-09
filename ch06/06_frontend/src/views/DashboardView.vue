<script setup>
import { onMounted, computed } from 'vue'
import { useContractStore } from '@/stores/contractStore'
import { useVerifyStore } from '@/stores/verifyStore'
import StatusPill from '@/components/StatusPill.vue'

const contract = useContractStore()
const verify = useVerifyStore()

onMounted(async () => {
  await Promise.all([contract.loadSummary(), contract.load('RESERVED')])
})

// 대시보드에 올릴 숫자는 "지금 사람이 손대야 하는 일"이 기준이다.
// 누적 대여 건수는 보기엔 좋지만 아무 행동도 부르지 않는다.
const kpis = computed(() => [
  { label: '확인 대기', value: verify.count, unit: '건', tone: verify.count ? 'bad' : 'ok' },
  { label: '연체', value: contract.summary.overdueContracts ?? 0, unit: '건',
    tone: contract.summary.overdueContracts ? 'bad' : 'ok' },
  { label: '오늘 인수 예정', value: contract.summary.reserved ?? 0, unit: '건', tone: 'info' },
  { label: '대여 중', value: contract.summary.pickedUp ?? 0, unit: '대', tone: 'info' },
])
</script>

<template>
  <div class="wrap">
    <h1 class="title">렌터카 운영 현황</h1>
    <p class="sub">확인 요청은 10초마다 자동으로 갱신된다</p>

    <div class="kpis">
      <div v-for="kpi in kpis" :key="kpi.label" class="kpi" :class="kpi.tone">
        <div class="lab">{{ kpi.label }}</div>
        <div class="val">{{ kpi.value }}<small>{{ kpi.unit }}</small></div>
      </div>
    </div>

    <div class="card" v-if="verify.count">
      <div class="hd">처리 대기 중인 번호 확인 요청</div>
      <div class="bd">
        <table class="grid">
          <tr><th>계약</th><th>예약 번호</th><th>인식 번호</th><th>차이</th><th></th></tr>
          <tr v-for="item in verify.pending" :key="item.id">
            <td class="mono">{{ item.contractNo }}</td>
            <td class="mono">{{ item.reservedPlate }}</td>
            <td class="mono">{{ item.recognizedPlate }}</td>
            <td>{{ item.diffSummary }}</td>
            <td><RouterLink to="/verifications">확인하기</RouterLink></td>
          </tr>
        </table>
      </div>
    </div>

    <div class="card">
      <div class="hd">오늘 인수 예정</div>
      <div class="bd">
        <table class="grid">
          <tr><th>계약</th><th>차량번호</th><th>차종</th><th>고객</th>
              <th>인수 예정</th><th>상태</th><th></th></tr>
          <tr v-for="row in contract.contracts" :key="row.contractNo">
            <td class="mono">{{ row.contractNo }}</td>
            <td class="mono">{{ row.plateNumber }}</td>
            <td>{{ row.modelName }}</td>
            <td>{{ row.customerName }}</td>
            <td>{{ new Date(row.rentFrom).toLocaleString('ko-KR') }}</td>
            <td><StatusPill :status="row.status" /></td>
            <td>
              <RouterLink :to="`/contracts/${row.contractNo}/pickup`">인수 처리</RouterLink>
            </td>
          </tr>
        </table>
      </div>
    </div>
  </div>
</template>

<style scoped>
.kpis { display: flex; gap: 10px; margin-bottom: 14px; }
.kpi { flex: 1; background: #fff; border: 1px solid var(--line); border-radius: 8px;
       padding: 12px 14px; }
.kpi .lab { font-size: 12px; color: var(--muted); }
.kpi .val { font-size: 26px; font-weight: 700; }
.kpi .val small { font-size: 12px; color: var(--muted); margin-left: 3px; }
.kpi.bad .val { color: var(--red); }
</style>
