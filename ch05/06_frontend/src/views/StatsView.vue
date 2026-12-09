<script setup>
import { onMounted, ref, computed } from 'vue'
import { overstayApi } from '../api/charging'

const stats = ref([])
const days = ref(7)

async function load() {
  stats.value = await overstayApi.stats(days.value)
}

onMounted(load)

const total = computed(() => stats.value.reduce((sum, r) => sum + r.count, 0))

// 비율은 화면에서 계산한다. 서버가 내려준 건수만으로 충분하고, 비율까지
// 서버가 주면 기간을 바꿀 때마다 API 를 다시 불러야 한다.
function ratio(row) {
  return total.value ? ((row.count / total.value) * 100).toFixed(1) : '0.0'
}

function barClass(verdict) {
  if (verdict === 'CANDIDATE' || verdict === 'CONFIRMED') return 'hi'
  if (verdict === 'UNKNOWN') return 'mid'
  return 'lo'
}
</script>

<template>
  <div class="wrap">
    <h1>이용 통계</h1>
    <p class="sub">최근 {{ days }}일 판정 분포</p>

    <div class="card">
      <div class="hd">판정값 분포<span class="r">전체 {{ total }}건</span></div>
      <div class="bd">
        <table class="grid">
          <thead><tr><th>판정</th><th class="num">건수</th><th class="num">비율</th><th style="width:40%"></th><th class="num">과태료 합계</th></tr></thead>
          <tbody>
            <tr v-for="row in stats" :key="row.verdict">
              <td>{{ row.label }}</td>
              <td class="num">{{ row.count }}</td>
              <td class="num">{{ ratio(row) }}%</td>
              <td>
                <div class="bar2"><i :class="barClass(row.verdict)" :style="{ width: ratio(row) + '%' }"></i></div>
              </td>
              <td class="num">{{ row.feeTotal.toLocaleString() }}원</td>
            </tr>
          </tbody>
        </table>
        <p class="note">
          확인 필요(UNKNOWN)의 비율이 꾸준히 오르면 판정 정책이 아니라 통신 품질을
          손봐야 한다는 뜻이다. 이 한 줄이 이 표를 보는 이유다.
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
h1 { font-size: 18px; }
.sub { color: #6b7280; font-size: 12px; margin-bottom: 12px; }
.hd .r { float: right; font-weight: 400; color: #6b7280; font-size: 12px; }
.num { text-align: right; }
.bar2 { background: #eef0f3; border-radius: 3px; height: 8px; }
.bar2 i { display: block; height: 8px; border-radius: 3px; background: #4c8dff; }
.bar2 i.hi { background: #e8743b; }
.bar2 i.mid { background: #f0b429; }
.bar2 i.lo { background: #3fa45b; }
.note { font-size: 12px; color: #6b7280; margin-top: 10px; }
</style>
