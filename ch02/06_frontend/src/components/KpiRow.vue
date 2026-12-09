<script setup>
import { computed } from 'vue'

/** 대시보드 상단의 요약 숫자 네 칸. */
const props = defineProps({
  summary: { type: Object, default: null },
})

const cards = computed(() => {
  const s = props.summary
  if (!s) return []
  return [
    { label: '현재 주차', value: s.parkedCount, unit: '대',
      note: `점유율 ${s.occupancyRate}%` },
    { label: '잔여 면수', value: s.remainingSpots, unit: '면',
      note: `총 ${s.totalSpots}면` },
    { label: '금일 매출', value: s.todayRevenue.toLocaleString(), unit: '원',
      note: '출차 기준' },
    { label: '미정산', value: s.unpaidCount, unit: '건',
      note: s.unpaidCount > 0 ? '확인 필요' : '없음',
      tone: s.unpaidCount > 0 ? 'bad' : 'ok' },
  ]
})
</script>

<template>
  <table class="kpi">
    <tr>
      <td v-for="card in cards" :key="card.label">
        <div class="lab">{{ card.label }}</div>
        <div class="val">{{ card.value }}<small>{{ card.unit }}</small></div>
        <div :class="['note', card.tone ?? 'muted']">{{ card.note }}</div>
      </td>
    </tr>
  </table>
</template>

<style scoped>
table.kpi { width: 100%; border-collapse: separate; border-spacing: 10px 0; margin-bottom: 14px; }
table.kpi td { background: #fff; border: 1px solid #dfe3e8; border-radius: 8px; padding: 12px 14px; width: 25%; vertical-align: top; }
.lab { font-size: 12px; color: #6b7280; }
.val { font-size: 24px; font-weight: 700; margin-top: 3px; }
.val small { font-size: 12px; font-weight: 600; color: #6b7280; margin-left: 3px; }
.note { font-size: 11px; margin-top: 3px; }
.note.muted { color: #6b7280; }
.note.ok { color: #15803d; }
.note.bad { color: #b42318; }
</style>
