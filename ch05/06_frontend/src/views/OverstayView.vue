<script setup>
import { onMounted, ref } from 'vue'
import { useOverstayStore } from '../stores/overstayStore'
import VerdictBadge from '../components/VerdictBadge.vue'

const store = useOverstayStore()
const adminId = ref('admin01')
const busy = ref(null)

onMounted(() => store.load(24))

function won(amount) {
  return (amount ?? 0).toLocaleString() + '원'
}

// 확정은 되돌릴 수 없으므로 한 번 더 묻는다. 목록에서 실수로 누르는
// 일이 실제로 생기고, 그 결과는 엉뚱한 사람에게 가는 과태료다.
async function confirm(row) {
  const ok = window.confirm(
    `${row.chargerCode} / ${row.plateNumber}\n초과 ${row.overMinutes}분, ${won(row.feeAmount)}\n장기 점유로 확정하겠습니까?`
  )
  if (!ok) return
  busy.value = row.sessionId
  try {
    await store.confirm(row.sessionId, adminId.value)
  } finally {
    busy.value = null
  }
}
</script>

<template>
  <div class="wrap">
    <h1>장기 점유 후보</h1>
    <p class="sub">최근 24시간 · 충전 완료 후 허용 체류 시간을 넘긴 차량</p>

    <div class="card">
      <div class="hd">
        후보 목록
        <span class="r">{{ store.candidates.length }}건</span>
      </div>
      <div class="bd">
        <table class="grid">
          <thead>
            <tr>
              <th>충전기</th><th>차량번호</th><th>소유자</th>
              <th>충전 완료</th><th class="num">체류</th><th class="num">허용</th>
              <th class="num">초과</th><th class="num">과태료</th>
              <th>판정</th><th></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in store.candidates" :key="row.judgementId">
              <td>{{ row.chargerCode }}</td>
              <td class="mono">{{ row.plateNumber ?? '-' }}</td>
              <td>{{ row.ownerName ?? '미등록' }}</td>
              <td>{{ row.chargeEndedAt?.slice(11, 16) ?? '-' }}</td>
              <td class="num">{{ row.dwellMinutes }}분</td>
              <td class="num">{{ row.graceMinutes }}분</td>
              <td class="num over">{{ row.overMinutes }}분</td>
              <td class="num">{{ won(row.feeAmount) }}</td>
              <td><VerdictBadge :verdict="row.verdict" /></td>
              <td>
                <button
                  v-if="row.verdict === 'CANDIDATE'"
                  class="btn"
                  :disabled="busy === row.sessionId"
                  @click="confirm(row)"
                >확정</button>
              </td>
            </tr>
            <tr v-if="!store.candidates.length">
              <td colspan="10" class="empty">장기 점유 후보가 없다.</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <div class="card">
      <div class="hd">
        확인 필요 (충전 상태를 알 수 없음)
        <span class="r">{{ store.review.length }}건</span>
      </div>
      <div class="bd">
        <p class="note">
          아래는 후보가 아니다. 충전기 응답이 끊겨 충전이 끝났는지 알 수 없는 구역이다.
          통신이 돌아오면 자동으로 다시 판정되므로, 과태료를 매기기 전에 현장을 확인한다.
        </p>
        <table class="grid">
          <thead>
            <tr><th>충전기</th><th>차량번호</th><th class="num">응답 누락</th><th>사유</th></tr>
          </thead>
          <tbody>
            <tr v-for="row in store.review" :key="row.judgementId">
              <td>{{ row.chargerCode }}</td>
              <td class="mono">{{ row.plateNumber ?? '-' }}</td>
              <td class="num">{{ Math.floor(row.dataGapSec / 60) }}분</td>
              <td>{{ row.reason }}</td>
            </tr>
            <tr v-if="!store.review.length">
              <td colspan="4" class="empty">확인이 필요한 구역이 없다.</td>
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
.num { text-align: right; }
.over { color: #b42318; font-weight: 700; }
.mono { font-family: monospace; }
.empty { color: #6b7280; text-align: center; padding: 14px; }
.note { font-size: 12px; color: #6b7280; margin-bottom: 8px; }
</style>
