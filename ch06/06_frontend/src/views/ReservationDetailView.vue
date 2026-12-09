<script setup>
import { onMounted } from 'vue'
import { useContractStore } from '@/stores/contractStore'
import StatusPill from '@/components/StatusPill.vue'

const props = defineProps({ contractNo: { type: String, required: true } })
const store = useContractStore()

onMounted(() => store.loadOne(props.contractNo))
</script>

<template>
  <div class="wrap" v-if="store.current">
    <h1 class="title">{{ store.current.contractNo }}</h1>
    <p class="sub">
      <StatusPill :status="store.current.status" :label="store.current.statusLabel" />
    </p>

    <div class="card">
      <div class="hd">계약 정보</div>
      <div class="bd">
        <table class="grid">
          <tr><th>차량번호</th><td class="mono">{{ store.current.plateNumber }}</td>
              <th>차종</th><td>{{ store.current.modelName }}</td></tr>
          <tr><th>고객</th><td>{{ store.current.customerName }}</td>
              <th>약정 시간</th><td>{{ store.current.plannedMinutes }}분</td></tr>
          <tr><th>인수 시각</th><td>{{ store.current.pickedUpAt ?? '-' }}</td>
              <th>반납 시각</th><td>{{ store.current.returnedAt ?? '-' }}</td></tr>
        </table>
      </div>
    </div>

    <RouterLink :to="`/contracts/${contractNo}/history`" class="btn">
      인수·반납 이력 보기
    </RouterLink>
  </div>
</template>

<style scoped>
a.btn { background: var(--blue); color: #fff; border-radius: 5px; padding: 8px 14px;
        text-decoration: none; font-size: 13px; font-weight: 700; }
</style>
