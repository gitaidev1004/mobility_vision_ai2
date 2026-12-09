<script setup>
import { onMounted, ref } from 'vue'
import { useChargingStore } from '../stores/chargingStore'
import { useOverstayStore } from '../stores/overstayStore'
import VerdictBadge from '../components/VerdictBadge.vue'

const charging = useChargingStore()
const overstay = useOverstayStore()
const adminId = ref('admin01')

onMounted(() => overstay.load(24))
</script>

<template>
  <div class="wrap">
    <h1>관리자 알림</h1>
    <p class="sub">장기 점유 알림과 확인이 필요한 구역</p>

    <div class="card">
      <div class="hd">통신 장애 구역<span class="r">{{ charging.staleChargers.length }}대</span></div>
      <div class="bd">
        <p class="note">
          충전기 응답이 10분 넘게 끊긴 구역이다. 이 구역의 차량은 장기 점유 후보로
          올리지 않고 여기에 모아 둔다. 현장 확인 뒤 수동으로 처리한다.
        </p>
        <table class="grid">
          <thead><tr><th>충전기</th><th>마지막 보고 상태</th><th class="num">누락 시간</th></tr></thead>
          <tbody>
            <tr v-for="c in charging.staleChargers" :key="c.chargerCode">
              <td>{{ c.chargerCode }}</td>
              <td>{{ c.state }}</td>
              <td class="num">{{ Math.floor(c.gapSeconds / 60) }}분</td>
            </tr>
            <tr v-if="!charging.staleChargers.length">
              <td colspan="3" class="empty">통신 장애 구역이 없다.</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <div class="card">
      <div class="hd">확정 대기<span class="r">{{ overstay.candidates.length }}건</span></div>
      <div class="bd">
        <table class="grid">
          <thead><tr><th>충전기</th><th>차량번호</th><th class="num">초과</th><th class="num">예상 과태료</th><th>판정</th></tr></thead>
          <tbody>
            <tr v-for="row in overstay.candidates" :key="row.judgementId">
              <td>{{ row.chargerCode }}</td>
              <td class="mono">{{ row.plateNumber ?? '-' }}</td>
              <td class="num">{{ row.overMinutes }}분</td>
              <td class="num">{{ row.feeAmount.toLocaleString() }}원</td>
              <td><VerdictBadge :verdict="row.verdict" /></td>
            </tr>
          </tbody>
        </table>
        <p class="note">확정자: {{ adminId }} · 확정은 장기 점유 화면에서 한다.</p>
      </div>
    </div>
  </div>
</template>

<style scoped>
h1 { font-size: 18px; }
.sub { color: #6b7280; font-size: 12px; margin-bottom: 12px; }
.hd .r { float: right; font-weight: 400; color: #6b7280; font-size: 12px; }
.num { text-align: right; }
.mono { font-family: monospace; }
.note { font-size: 12px; color: #6b7280; margin-bottom: 8px; }
.empty { color: #6b7280; text-align: center; padding: 14px; }
</style>
