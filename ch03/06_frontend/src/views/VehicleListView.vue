<script setup>
import { onMounted, ref } from 'vue'

import DataTable from '@/components/DataTable.vue'
import StatusPill from '@/components/StatusPill.vue'
import authApi from '@/api/authApi'
import { useVehicleStore } from '@/stores/vehicleStore'

// 입주민 차량 등록·해제 화면.
const store = useVehicleStore()
const form = ref({ plateNumber: '', modelName: '', color: '' })

const columns = [
  { key: 'plateNumber', label: '차량번호', width: '120px' },
  { key: 'usageLabel', label: '사용 구분', width: '90px' },
  { key: 'modelName', label: '차종' },
  { key: 'color', label: '색상', width: '80px' },
  { key: 'statusLabel', label: '상태', width: '90px' },
  { key: 'action', label: '', width: '80px' },
]

onMounted(async () => {
  const { data } = await authApi.myHousehold()
  store.setQuota(data.parkingQuota)
  await store.fetchVehicles()
})

async function handleRegister() {
  try {
    await store.registerVehicle({
      plateNumber: form.value.plateNumber.replace(/[\s-]/g, ''),
      modelName: form.value.modelName || null,
      color: form.value.color || null,
    })
    form.value = { plateNumber: '', modelName: '', color: '' }
  } catch (error) {
    // 중복 등록이면 서버가 보낸 메시지가 저장소에 담겨 아래에 뜬다.
  }
}

async function handleRemove(vehicle) {
  if (!window.confirm(`${vehicle.plateNumber} 등록을 해제할까요?`)) return
  await store.removeVehicle(vehicle.vehicleId)
}
</script>

<template>
  <section class="card">
    <h2>내 차량 등록</h2>
    <p class="muted">
      등록 {{ store.activeCount }}대 / 배정 {{ store.quota }}대 ·
      남은 자리 {{ store.remaining }}대
    </p>

    <form class="inline" @submit.prevent="handleRegister">
      <input v-model.trim="form.plateNumber" placeholder="12가3456" required />
      <input v-model.trim="form.modelName" placeholder="차종" />
      <input v-model.trim="form.color" placeholder="색상" />
      <button type="submit" :disabled="!store.canRegister || store.loading">
        등록
      </button>
    </form>

    <p v-if="!store.canRegister" class="message warn">
      배정 대수를 모두 썼습니다. 추가 등록은 관리사무소에 문의해 주세요.
    </p>
    <p v-if="store.errorMessage" class="message error">{{ store.errorMessage }}</p>
  </section>

  <section class="card">
    <DataTable
      :columns="columns"
      :rows="store.vehicles"
      row-key="vehicleId"
      :loading="store.loading"
      empty-text="등록된 차량이 없습니다."
    >
      <template #cell-plateNumber="{ value }">
        <span class="mono">{{ value }}</span>
      </template>
      <template #cell-statusLabel="{ row }">
        <StatusPill :value="row.status" :label="row.statusLabel" />
      </template>
      <template #cell-action="{ row }">
        <button type="button" class="link danger" @click.stop="handleRemove(row)">
          해제
        </button>
      </template>
    </DataTable>
  </section>
</template>
