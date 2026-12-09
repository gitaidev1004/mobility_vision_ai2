<script setup>
import { computed } from 'vue'

/**
 * 요금 내역 패널.
 *
 * 금액 하나만 크게 보여 주고 끝내면 이용자가 납득하지 못한다. "2시간 10분 ·
 * 기본 5,000원 · 방문 할인 -500원 · 청구 4,500원"처럼 계산 과정을 그대로
 * 보여 줘야 창구로 오는 문의가 줄어든다.
 */
const props = defineProps({
  breakdown: { type: Object, default: null },
})

function money(value) {
  return `${(value ?? 0).toLocaleString()}원`
}

const duration = computed(() => {
  const minutes = props.breakdown?.parkedMinutes ?? 0
  return `${Math.floor(minutes / 60)}시간 ${minutes % 60}분`
})

const rows = computed(() => {
  const b = props.breakdown
  if (!b) return []
  const list = [
    { label: '주차 시간', value: duration.value },
    { label: '무료 시간', value: `${b.freeMinutes}분` },
    { label: '과금 시간', value: `${b.chargeableMinutes}분` },
    { label: '기본 금액', value: money(b.grossAmount) },
  ]
  if (b.dayCount > 1) {
    list.push({ label: '적용 일수', value: `${b.dayCount}일 (일 상한 적용)` })
  }
  if (b.discountAmount > 0) {
    list.push({
      label: '할인',
      value: `-${money(b.discountAmount)}`,
      note: b.discountNames?.join(', '),
    })
  }
  return list
})
</script>

<template>
  <div v-if="breakdown" class="panel">
    <div v-if="breakdown.seasonPass" class="exempt">
      정기권 차량입니다. 주차 요금이 면제됩니다.
    </div>
    <table class="kv">
      <tr v-for="row in rows" :key="row.label">
        <th>{{ row.label }}</th>
        <td>
          {{ row.value }}
          <span v-if="row.note" class="note">({{ row.note }})</span>
        </td>
      </tr>
    </table>
    <div class="total">
      <span>청구 금액</span>
      <strong>{{ money(breakdown.finalAmount) }}</strong>
    </div>
  </div>
  <p v-else class="empty">차량번호를 조회하면 예상 금액이 표시됩니다.</p>
</template>

<style scoped>
.panel { border: 1px solid #dfe3e8; border-radius: 8px; padding: 12px; background: #fff; }
.exempt { background: #dbeafe; color: #1d4ed8; border-radius: 5px; padding: 8px 10px; font-size: 13px; margin-bottom: 10px; }
.kv { width: 100%; border-collapse: collapse; }
.kv th { width: 34%; text-align: left; background: #f3f4f6; border: 1px solid #e3e6ea; padding: 6px 9px; font-size: 12px; color: #42474f; }
.kv td { border: 1px solid #e3e6ea; padding: 6px 9px; font-size: 13px; }
.note { color: #6b7280; font-size: 11px; }
.total { display: flex; justify-content: space-between; align-items: center; margin-top: 10px; padding-top: 10px; border-top: 2px solid #1f2937; }
.total strong { font-size: 22px; }
.empty { color: #9ca3af; font-size: 13px; }
</style>
