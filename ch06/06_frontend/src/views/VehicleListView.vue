<script setup>
import { ref, onMounted, computed } from 'vue'
import { vehicleApi } from '@/api/rentalApi'
import StatusPill from '@/components/StatusPill.vue'

const vehicles = ref([])
const keyword = ref('')
const availableOnly = ref(false)

async function load() {
  const { data } = await vehicleApi.list(availableOnly.value)
  vehicles.value = data
}
onMounted(load)

// 검색은 서버를 다시 부르지 않고 화면에서 거른다. 보유 차량은 많아야 수백
// 대여서 한 번 받아 두면 충분하고, 담당자가 글자를 칠 때마다 요청을 보내면
// 오히려 느리게 느껴진다.
const filtered = computed(() => {
  const key = keyword.value.replace(/\s/g, '')
  if (!key) return vehicles.value
  return vehicles.value.filter((v) =>
    v.plateNumber.includes(key) || v.modelName.includes(key))
})
</script>

<template>
  <div class="wrap">
    <h1 class="title">보유 차량</h1>
    <p class="sub">번호가 한 글자만 다른 차량이 섞여 있으니 차급까지 확인한다</p>

    <div class="card">
      <div class="bd">
        <input v-model="keyword" placeholder="차량번호 또는 차종" />
        <label>
          <input type="checkbox" v-model="availableOnly" @change="load" />
          대여 가능만
        </label>
        <RouterLink to="/vehicles/new" class="btn">차량 등록</RouterLink>
      </div>
    </div>

    <div class="card">
      <div class="hd">차량 {{ filtered.length }}대</div>
      <div class="bd">
        <table class="grid">
          <tr><th>차량번호</th><th>차종</th><th>차급</th><th>연식</th>
              <th>주행거리</th><th>상태</th></tr>
          <tr v-for="v in filtered" :key="v.plateNumber">
            <td class="mono">{{ v.plateNumber }}</td>
            <td>{{ v.modelName }}</td>
            <td>{{ v.grade }}</td>
            <td>{{ v.modelYear }}</td>
            <td class="mono">{{ v.odometerKm.toLocaleString() }}km</td>
            <td><StatusPill :status="v.status" :label="v.statusLabel" /></td>
          </tr>
        </table>
      </div>
    </div>
  </div>
</template>

<style scoped>
input[type="text"], input:not([type]) { border: 1px solid var(--line);
  border-radius: 5px; padding: 7px 10px; margin-right: 10px; }
label { margin-right: 14px; font-size: 13px; }
a.btn { background: var(--blue); color: #fff; border-radius: 5px; padding: 8px 14px;
        text-decoration: none; font-size: 13px; font-weight: 700; }
</style>
