<script setup>
import { onMounted, ref } from 'vue'

import DataTable from '@/components/DataTable.vue'
import StatusPill from '@/components/StatusPill.vue'
import adminApi from '@/api/adminApi'
import { useAlertStore } from '@/stores/alertStore'

// 관리사무소 승인 대시보드. 대기 목록과 알림 건수를 한 화면에 모은다.
const alertStore = useAlertStore()
const pending = ref([])
const loading = ref(false)
const message = ref('')

const columns = [
  { key: 'visitFrom', label: '방문 예정', width: '140px' },
  { key: 'plateNumber', label: '차량번호', width: '110px' },
  { key: 'householdId', label: '세대', width: '70px' },
  { key: 'visitorName', label: '방문자', width: '80px' },
  { key: 'purpose', label: '목적' },
  { key: 'action', label: '처리', width: '130px' },
]

onMounted(refresh)

async function refresh() {
  loading.value = true
  try {
    pending.value = await adminApi.pending()
    await alertStore.fetchAlerts()
  } finally {
    loading.value = false
  }
}

async function approve(row) {
  message.value = ''
  try {
    await adminApi.approve(row.visitId)
    pending.value = pending.value.filter((v) => v.visitId !== row.visitId)
    message.value = `${row.plateNumber} 예약을 승인했습니다.`
  } catch (error) {
    // 다른 담당자가 먼저 처리했으면 409 가 온다. 목록을 새로 고쳐
    // 사라진 건을 지워 준다.
    message.value = error.message
    await refresh()
  }
}

async function reject(row) {
  const reason = window.prompt('반려 사유를 입력해 주세요.')
  if (!reason) return
  try {
    await adminApi.reject(row.visitId, reason)
    pending.value = pending.value.filter((v) => v.visitId !== row.visitId)
    message.value = `${row.plateNumber} 예약을 반려했습니다.`
  } catch (error) {
    message.value = error.message
    await refresh()
  }
}

function formatTime(value) {
  return value ? new Date(value).toLocaleString('ko-KR', {
    month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit',
  }) : '-'
}
</script>

<template>
  <section class="kpi-row">
    <div class="kpi">
      <p class="lab">승인 대기</p>
      <p class="val">{{ pending.length }}</p>
    </div>
    <div class="kpi">
      <p class="lab">미처리 알림</p>
      <p class="val">{{ alertStore.openCount }}</p>
    </div>
    <div class="kpi">
      <p class="lab">미등록 차량</p>
      <p class="val">{{ alertStore.unregisteredCount }}</p>
    </div>
    <div class="kpi">
      <p class="lab">번호 확인 필요</p>
      <p class="val">{{ alertStore.reviewCount }}</p>
    </div>
  </section>

  <section class="card">
    <h2>방문 예약 승인 대기</h2>
    <p v-if="message" class="message info">{{ message }}</p>

    <DataTable
      :columns="columns"
      :rows="pending"
      row-key="visitId"
      :loading="loading"
      empty-text="승인을 기다리는 예약이 없습니다."
    >
      <template #cell-visitFrom="{ row }">
        {{ formatTime(row.visitFrom) }}<br />
        <small class="muted">~ {{ formatTime(row.visitTo) }}</small>
      </template>
      <template #cell-plateNumber="{ value }">
        <span class="mono">{{ value }}</span>
      </template>
      <template #cell-action="{ row }">
        <button type="button" @click.stop="approve(row)">승인</button>
        <button type="button" class="sec" @click.stop="reject(row)">반려</button>
      </template>
    </DataTable>
  </section>

  <section class="card">
    <h3>확인이 필요한 알림</h3>
    <ul class="plain">
      <li v-for="alert in alertStore.alerts.slice(0, 5)" :key="alert.alertId">
        <StatusPill :value="alert.alertType" :label="alert.alertLabel" />
        <span class="mono">{{ alert.plateNumber }}</span>
        {{ alert.message }}
      </li>
    </ul>
    <RouterLink :to="{ name: 'admin-alerts' }">알림 전체 보기</RouterLink>
  </section>
</template>
