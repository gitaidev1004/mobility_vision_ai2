<script setup>
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'

import DataTable from '@/components/DataTable.vue'
import StatusPill from '@/components/StatusPill.vue'
import { useVisitStore } from '@/stores/visitStore'

// 예약 목록 화면. 입주민은 자기 세대 것만 보이고, 그 제한은 서버가 건다.
const store = useVisitStore()
const router = useRouter()

const columns = [
  { key: 'plateNumber', label: '차량번호', width: '110px' },
  { key: 'visitorName', label: '방문자', width: '90px' },
  { key: 'visitFrom', label: '방문 예정', width: '160px' },
  { key: 'statusLabel', label: '상태', width: '90px' },
  { key: 'entryVerdictLabel', label: '입차 결과', width: '110px' },
  { key: 'action', label: '', width: '70px' },
]

onMounted(() => store.fetchVisits())

function formatTime(value) {
  return value ? new Date(value).toLocaleString('ko-KR', {
    month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  }) : '-'
}

function goDetail(row) {
  router.push({ name: 'visit-detail', params: { visitId: row.visitId } })
}

async function handleCancel(row) {
  if (!window.confirm(`${row.plateNumber} 예약을 취소할까요?`)) return
  try {
    await store.cancelVisit(row.visitId)
  } catch (error) {
    window.alert(error.message)
  }
}
</script>

<template>
  <section class="card">
    <h2>방문 예약 목록</h2>
    <p class="muted">전체 {{ store.visits.length }}건 · 대기 {{ store.waitingCount }}건</p>
    <p v-if="store.errorMessage" class="message error">{{ store.errorMessage }}</p>
  </section>

  <section class="card">
    <DataTable
      :columns="columns"
      :rows="store.visits"
      row-key="visitId"
      :loading="store.loading"
      empty-text="신청한 방문 예약이 없습니다."
      @row-click="goDetail"
    >
      <template #cell-plateNumber="{ value }">
        <span class="mono">{{ value }}</span>
      </template>
      <template #cell-visitFrom="{ value }">{{ formatTime(value) }}</template>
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
      <template #cell-action="{ row }">
        <button
          v-if="['REQUESTED', 'APPROVED'].includes(row.status)"
          type="button"
          class="link danger"
          @click.stop="handleCancel(row)"
        >
          취소
        </button>
      </template>
    </DataTable>
  </section>
</template>
