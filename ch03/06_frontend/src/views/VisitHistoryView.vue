<script setup>
import { onMounted } from 'vue'

import DataTable from '@/components/DataTable.vue'
import DateRangePicker from '@/components/DateRangePicker.vue'
import StatusPill from '@/components/StatusPill.vue'
import { useVisitStore } from '@/stores/visitStore'

// 방문 이력 검색 화면. 기간과 차량번호, 상태로 거른다.
const store = useVisitStore()

const columns = [
  { key: 'visitFrom', label: '방문 예정', width: '140px' },
  { key: 'plateNumber', label: '차량번호', width: '110px' },
  { key: 'visitorName', label: '방문자', width: '80px' },
  { key: 'statusLabel', label: '상태', width: '80px' },
  { key: 'enteredAt', label: '입차', width: '130px' },
  { key: 'entryVerdictLabel', label: '판정', width: '100px' },
]

const STATUSES = [
  { value: '', label: '전체' },
  { value: 'REQUESTED', label: '승인 대기' },
  { value: 'APPROVED', label: '승인' },
  { value: 'REJECTED', label: '반려' },
  { value: 'CANCELLED', label: '취소' },
  { value: 'ENTERED', label: '입차' },
  { value: 'COMPLETED', label: '완료' },
  { value: 'EXPIRED', label: '기간 만료' },
]

onMounted(() => store.fetchHistory())

function search() {
  store.fetchHistory()
}

function formatTime(value) {
  return value ? new Date(value).toLocaleString('ko-KR', {
    month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  }) : '-'
}
</script>

<template>
  <section class="card">
    <h2>방문 이력 검색</h2>
    <div class="inline">
      <input
        v-model.trim="store.filter.plateNumber"
        placeholder="차량번호 일부 (예: 62나)"
        @keyup.enter="search"
      />
      <select v-model="store.filter.status">
        <option v-for="item in STATUSES" :key="item.value" :value="item.value">
          {{ item.label }}
        </option>
      </select>
      <DateRangePicker
        v-model:from="store.filter.from"
        v-model:to="store.filter.to"
        @search="search"
      />
    </div>
    <p class="muted">검색 결과 {{ store.visits.length }}건</p>
    <p v-if="store.errorMessage" class="message error">{{ store.errorMessage }}</p>
  </section>

  <section class="card">
    <DataTable
      :columns="columns"
      :rows="store.visits"
      row-key="visitId"
      :loading="store.loading"
      empty-text="조건에 맞는 방문 이력이 없습니다."
    >
      <template #cell-visitFrom="{ value }">{{ formatTime(value) }}</template>
      <template #cell-enteredAt="{ value }">{{ formatTime(value) }}</template>
      <template #cell-plateNumber="{ value }">
        <span class="mono">{{ value }}</span>
      </template>
      <template #cell-statusLabel="{ row }">
        <StatusPill :value="row.status" :label="row.statusLabel" />
      </template>
      <template #cell-entryVerdictLabel="{ row }">
        <StatusPill
          v-if="row.entryVerdict"
          :value="row.entryVerdict"
          :label="row.entryVerdictLabel"
        />
        <span v-else class="muted">-</span>
      </template>
    </DataTable>
  </section>
</template>
