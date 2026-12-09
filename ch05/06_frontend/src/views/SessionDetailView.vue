<script setup>
import { onMounted, ref } from 'vue'
import { sessionApi, overstayApi } from '../api/charging'
import VerdictBadge from '../components/VerdictBadge.vue'
import DwellTimer from '../components/DwellTimer.vue'

const props = defineProps({ id: { type: [String, Number], required: true } })

const session = ref(null)
const meters = ref([])
const history = ref([])

onMounted(async () => {
  // 세 요청을 한꺼번에 보낸다. 차례로 보내면 왕복 시간이 세 배가 된다.
  const [s, m, h] = await Promise.all([
    sessionApi.get(props.id),
    sessionApi.meters(props.id),
    overstayApi.history(props.id),
  ])
  session.value = s
  meters.value = m
  history.value = h
})

/**
 * 종료 보고를 못 받은 세션의 종료 시각을 역산한다.
 *
 * 추정이라는 점을 화면에도 적는다. 추정값을 확정값과 같은 모양으로
 * 보여 주면, 나중에 그 숫자가 어디서 왔는지 아무도 모르게 된다.
 */
async function inferEnd() {
  session.value = await sessionApi.inferEnd(props.id)
}
</script>

<template>
  <div class="wrap" v-if="session">
    <h1>{{ session.sessionCode }}</h1>
    <p class="sub">{{ session.chargerCode }} · {{ session.plateNumber ?? '번호 미확인' }}</p>

    <div class="card">
      <div class="hd">충전 세션</div>
      <div class="bd">
        <table class="kv">
          <tr><th>상태</th><td>{{ session.statusLabel }}</td>
              <th>충전량</th><td>{{ session.energyWh.toLocaleString() }} Wh</td></tr>
          <tr><th>충전 시작</th><td>{{ session.startedAt?.slice(11, 19) ?? '-' }}</td>
              <th>충전 종료</th><td>{{ session.endedAt?.slice(11, 19) ?? '-' }}</td></tr>
          <tr><th>커넥터 분리</th><td>{{ session.unpluggedAt?.slice(11, 19) ?? '아직 꽂혀 있음' }}</td>
              <th>충전 시간</th><td>{{ session.chargingMinutes ?? '-' }}분</td></tr>
          <tr><th>완료 후 체류</th>
              <td colspan="3"><DwellTimer :minutes="session.dwellMinutes" /></td></tr>
        </table>
        <p v-if="!session.endedAt" class="note">
          종료 보고를 받지 못했다.
          <button class="btn sec" @click="inferEnd">적산 기록으로 추정</button>
        </p>
      </div>
    </div>

    <div class="card">
      <div class="hd">판정 이력<span class="r">{{ history.length }}건</span></div>
      <div class="bd">
        <table class="grid">
          <thead><tr><th>판정</th><th class="num">체류</th><th class="num">초과</th>
            <th class="num">누락</th><th class="num">과태료</th><th>사유</th></tr></thead>
          <tbody>
            <tr v-for="h in history" :key="h.judgementId">
              <td><VerdictBadge :verdict="h.verdict" /></td>
              <td class="num">{{ h.dwellMinutes }}분</td>
              <td class="num">{{ h.overMinutes }}분</td>
              <td class="num">{{ h.dataGapSec }}초</td>
              <td class="num">{{ h.feeAmount.toLocaleString() }}원</td>
              <td>{{ h.reason }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <div class="card">
      <div class="hd">적산 기록<span class="r">{{ meters.length }}건</span></div>
      <div class="bd">
        <table class="grid">
          <thead><tr><th>시각</th><th class="num">적산(Wh)</th><th class="num">전류(A)</th><th class="num">SOC</th></tr></thead>
          <tbody>
            <tr v-for="m in meters.slice(0, 12)" :key="m.meterId">
              <td>{{ m.sampledAt?.slice(11, 19) }}</td>
              <td class="num">{{ m.energyWh.toLocaleString() }}</td>
              <td class="num">{{ m.currentA }}</td>
              <td class="num">{{ m.socPercent ?? '-' }}%</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<style scoped>
h1 { font-size: 18px; }
.sub { color: #6b7280; font-size: 12px; margin-bottom: 12px; }
.hd .r { float: right; font-weight: 400; color: #6b7280; font-size: 12px; }
.kv { width: 100%; border-collapse: collapse; }
.kv th { width: 15%; background: #f3f4f6; border: 1px solid #e3e6ea; padding: 5px 8px; text-align: left; font-size: 13px; }
.kv td { border: 1px solid #e3e6ea; padding: 5px 8px; font-size: 13px; }
.num { text-align: right; }
.note { font-size: 12px; color: #92400e; margin-top: 8px; }
</style>
