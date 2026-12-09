<script setup>
import { ref, onMounted } from 'vue'
import { useContractStore } from '@/stores/contractStore'
import StatusPill from '@/components/StatusPill.vue'

const store = useContractStore()
const status = ref('RESERVED')

const TABS = [
  { key: 'RESERVED', label: '예약' },
  { key: 'PICKED_UP', label: '대여 중' },
  { key: 'RETURNED', label: '반납' },
  { key: 'CLOSED', label: '종료' },
  { key: 'CANCELLED', label: '취소' },
]

function select(key) {
  status.value = key
  store.load(key)
}
onMounted(() => store.load(status.value))
</script>

<template>
  <div class="wrap">
    <h1 class="title">예약·계약</h1>
    <p class="sub">예약과 계약은 같은 테이블이다. 상태로만 구분한다</p>

    <div class="tabs">
      <button v-for="tab in TABS" :key="tab.key"
              :class="{ on: status === tab.key }" @click="select(tab.key)">
        {{ tab.label }}
      </button>
    </div>

    <div class="card">
      <div class="hd">{{ store.contracts.length }}건</div>
      <div class="bd">
        <table class="grid">
          <tr><th>계약</th><th>차량번호</th><th>차종</th><th>고객</th>
              <th>대여 기간</th><th>상태</th><th></th></tr>
          <tr v-for="row in store.contracts" :key="row.contractNo">
            <td class="mono">
              <RouterLink :to="`/contracts/${row.contractNo}`">
                {{ row.contractNo }}
              </RouterLink>
            </td>
            <td class="mono">{{ row.plateNumber }}</td>
            <td>{{ row.modelName }}</td>
            <td>{{ row.customerName }}</td>
            <td>{{ row.rentFrom?.slice(0, 16) }} ~ {{ row.rentTo?.slice(0, 16) }}</td>
            <td>
              <StatusPill :status="row.status" :label="row.statusLabel" />
              <span v-if="row.overdue" class="pill bad">연체</span>
            </td>
            <td>
              <RouterLink v-if="row.status === 'RESERVED'"
                          :to="`/contracts/${row.contractNo}/pickup`">인수</RouterLink>
              <RouterLink v-else-if="row.status === 'PICKED_UP'"
                          :to="`/contracts/${row.contractNo}/return`">반납</RouterLink>
            </td>
          </tr>
        </table>
      </div>
    </div>
  </div>
</template>

<style scoped>
.tabs { margin-bottom: 12px; }
.tabs button { background: #fff; border: 1px solid var(--line); border-radius: 5px;
  padding: 7px 14px; margin-right: 6px; cursor: pointer; font-size: 13px; }
.tabs button.on { background: var(--blue); color: #fff; border-color: var(--blue); }
</style>
