<script setup>
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'

import StatusPill from '@/components/StatusPill.vue'
import authApi from '@/api/authApi'
import { useAuthStore } from '@/stores/authStore'
import { useVehicleStore } from '@/stores/vehicleStore'
import { useVisitStore } from '@/stores/visitStore'

// 입주민 대시보드. 내 차량과 다가오는 방문 예약을 한 화면에 모은다.
const auth = useAuthStore()
const vehicleStore = useVehicleStore()
const visitStore = useVisitStore()
const router = useRouter()

onMounted(async () => {
  // 세대 정보를 먼저 받아 와야 등록 가능 대수를 계산할 수 있다.
  const { data } = await authApi.myHousehold()
  vehicleStore.setQuota(data.parkingQuota)
  await Promise.all([vehicleStore.fetchVehicles(), visitStore.fetchVisits()])
})

function goDetail(visit) {
  router.push({ name: 'visit-detail', params: { visitId: visit.visitId } })
}
</script>

<template>
  <section class="kpi-row">
    <div class="kpi">
      <p class="lab">우리 세대</p>
      <p class="val">{{ auth.householdName }}</p>
    </div>
    <div class="kpi">
      <p class="lab">등록 차량</p>
      <p class="val">{{ vehicleStore.activeCount }}<small>/{{ vehicleStore.quota }}</small></p>
    </div>
    <div class="kpi">
      <p class="lab">승인 대기</p>
      <p class="val">{{ visitStore.waitingCount }}</p>
    </div>
    <div class="kpi">
      <p class="lab">승인 완료</p>
      <p class="val">{{ visitStore.approvedCount }}</p>
    </div>
  </section>

  <section class="card">
    <h2>내 차량</h2>
    <p v-if="!vehicleStore.canRegister" class="message warn">
      배정된 {{ vehicleStore.quota }}대를 모두 등록했습니다. 새 차량을 등록하려면
      기존 차량의 등록을 먼저 해제해 주세요.
    </p>
    <ul class="plain">
      <li v-for="vehicle in vehicleStore.vehicles" :key="vehicle.vehicleId">
        <strong class="mono">{{ vehicle.plateNumber }}</strong>
        {{ vehicle.modelName }} · {{ vehicle.color }}
        <StatusPill :value="vehicle.status" :label="vehicle.statusLabel" />
      </li>
    </ul>
    <RouterLink :to="{ name: 'vehicle-list' }">차량 관리로 이동</RouterLink>
  </section>

  <section class="card">
    <h2>다가오는 방문 예약</h2>
    <p v-if="!visitStore.upcoming.length" class="muted">예정된 방문이 없습니다.</p>
    <ul class="plain">
      <li
        v-for="visit in visitStore.upcoming"
        :key="visit.visitId"
        class="clickable"
        @click="goDetail(visit)"
      >
        <strong class="mono">{{ visit.plateNumber }}</strong>
        {{ visit.visitorName ?? '방문자' }} ·
        {{ new Date(visit.visitFrom).toLocaleString('ko-KR') }}
        <StatusPill :value="visit.status" :label="visit.statusLabel" />
      </li>
    </ul>
    <RouterLink :to="{ name: 'visit-request' }">방문 예약 신청</RouterLink>
  </section>
</template>
