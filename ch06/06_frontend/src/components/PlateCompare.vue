<script setup>
import { computed } from 'vue'
import StatusPill from './StatusPill.vue'

/**
 * 예약 번호와 인식 번호를 글자 단위로 견주어 보여 준다.
 *
 * 담당자가 두 문자열을 눈으로 대조하게 두면 안 된다. 34허1721 과 34허1727 은
 * 나란히 놓고 봐도 한참 걸린다. 다른 자리를 빨갛게 칠해 주면 1초면 끝난다.
 */
const props = defineProps({
  reserved: { type: String, required: true },
  recognized: { type: String, default: '' },
  verdict: { type: String, default: 'UNREADABLE' },
  detectConfidence: { type: Number, default: 0 },
  ocrConfidence: { type: Number, default: 0 },
  reason: { type: String, default: '' },
})

// 길이가 다르면 자리를 맞출 수 없다. 그때는 전체를 다름으로 표시한다.
const sameLength = computed(() =>
  props.recognized.length === props.reserved.length)

const cells = computed(() => {
  const max = Math.max(props.reserved.length, props.recognized.length)
  return Array.from({ length: max }, (_, i) => ({
    index: i,
    left: props.reserved[i] ?? ' ',
    right: props.recognized[i] ?? ' ',
    diff: !sameLength.value || props.reserved[i] !== props.recognized[i],
  }))
})

const confidenceTone = (value) =>
  value >= 0.8 ? 'ok' : value >= 0.45 ? 'warn' : 'bad'
</script>

<template>
  <div class="card">
    <div class="hd">
      AI 인식 결과 비교
      <StatusPill :status="verdict" />
    </div>
    <div class="bd">
      <table class="cmp">
        <tr>
          <th>예약</th>
          <td v-for="cell in cells" :key="`r${cell.index}`"
              :class="{ diff: cell.diff }">{{ cell.left }}</td>
        </tr>
        <tr>
          <th>인식</th>
          <td v-for="cell in cells" :key="`c${cell.index}`"
              :class="{ diff: cell.diff }">{{ cell.right }}</td>
        </tr>
      </table>

      <p class="reason">{{ reason }}</p>
      <p class="conf">
        탐지 <span :class="confidenceTone(detectConfidence)">
          {{ detectConfidence.toFixed(3) }}</span>
        · 인식 <span :class="confidenceTone(ocrConfidence)">
          {{ ocrConfidence.toFixed(3) }}</span>
      </p>
    </div>
  </div>
</template>

<style scoped>
table.cmp { border-collapse: collapse; margin-bottom: 8px; }
table.cmp th { font-size: 11px; color: #6b7280; padding-right: 8px; text-align: right; }
table.cmp td { font-family: 'D2Coding', monospace; font-size: 22px; width: 30px;
               text-align: center; border-bottom: 2px solid #e5e7eb; }
table.cmp td.diff { color: #b42318; border-bottom-color: #b42318; font-weight: 700; }
.reason { font-size: 12px; color: #42474f; margin-bottom: 4px; }
.conf { font-size: 12px; color: #6b7280; }
.conf .ok { color: #15803d; font-weight: 700; }
.conf .warn { color: #92400e; font-weight: 700; }
.conf .bad { color: #b42318; font-weight: 700; }
</style>
