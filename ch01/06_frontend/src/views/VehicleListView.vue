<script setup>
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'

import DataTable from '@/components/DataTable.vue'
import SearchBar from '@/components/SearchBar.vue'
import { useVehicleStore } from '@/stores/vehicleStore'

// 차량 목록 화면: 검색 + 목록 + 상세 이동의 기본 패턴을 보여 준다.
const store = useVehicleStore()
const router = useRouter()

const columns = [
  { key: 'plateNumber', label: '차량번호', width: '120px' },
  { key: 'ownerName', label: '소유자', width: '100px' },
  { key: 'usageLabel', label: '사용 구분', width: '90px' },
  { key: 'modelName', label: '차종' },
  { key: 'color', label: '색상', width: '80px' },
  { key: 'registered', label: '상태', width: '80px' },
]

onMounted(() => {
  store.fetchVehicles()
})

function handleSearch() {
  store.fetchVehicles()
}

function goDetail(row) {
  // 상세 화면은 2장에서 추가한다. 지금은 인식 화면으로 번호를 넘긴다.
  router.push({ name: 'recognition', query: { plate: row.plateNumber } })
}
</script>

<template>
  <section class="card">
    <h2>차량 목록</h2>

    <SearchBar
      v-model="store.keyword"
      placeholder="차량번호 일부를 입력하세요 (예: 12가)"
      :loading="store.loading"
      @search="handleSearch"
    />

    <p v-if="store.errorMessage" class="message error">{{ store.errorMessage }}</p>
    <p class="muted">검색 결과 {{ store.total }}건</p>
  </section>

  <section class="card">
    <DataTable
      :columns="columns"
      :rows="store.vehicles"
      row-key="vehicleId"
      :loading="store.loading"
      empty-text="등록된 차량이 없습니다. 차량 등록 화면에서 먼저 등록해 주세요."
      @row-click="goDetail"
    >
      <!-- 상태 열은 글자 대신 배지로 표시한다. -->
      <template #cell-registered="{ value }">
        <span class="badge" :class="value ? 'auto' : 'retake'">
          {{ value ? '사용 중' : '해제됨' }}
        </span>
      </template>
    </DataTable>
  </section>
</template>
