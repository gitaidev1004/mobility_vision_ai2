<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { vehicleApi } from '@/api/rentalApi'

const router = useRouter()
const form = ref({ plateNumber: '', modelName: '', grade: '준중형',
  modelYear: 2025, odometerKm: 0 })
const error = ref('')
const warning = ref('')

/**
 * 번호를 입력하는 동안 한 글자만 다른 보유 차량을 미리 찾아 보여 준다.
 *
 * 등록 단계에서 알려 주는 것이 가장 싸다. 등록이 끝난 뒤에는 그 두 대가
 * 평생 헷갈린다.
 */
async function checkNeighbours() {
  warning.value = ''
  const plate = form.value.plateNumber.replace(/\s/g, '')
  if (plate.length < 7) return
  try {
    const { data } = await vehicleApi.neighbours(plate)
    if (data.length) {
      warning.value = `번호가 한 글자 다른 보유 차량이 있다: ` +
        data.map((v) => `${v.plateNumber}(${v.modelName})`).join(', ')
    }
  } catch {
    // 이 검사는 보조 기능이므로 실패해도 등록을 막지 않는다.
  }
}

async function submit() {
  error.value = ''
  try {
    await vehicleApi.register(form.value)
    router.push('/vehicles')
  } catch (e) {
    error.value = e.message
  }
}
</script>

<template>
  <div class="wrap">
    <h1 class="title">차량 등록</h1>
    <p class="sub">차량번호는 공백 없이 입력한다. 서버에서 한 번 더 정규화한다</p>

    <div class="card">
      <div class="bd">
        <label>차량번호
          <input v-model="form.plateNumber" class="mono" @blur="checkNeighbours"
                 placeholder="34허1721" />
        </label>
        <label>차종 <input v-model="form.modelName" /></label>
        <label>차급 <input v-model="form.grade" /></label>
        <label>연식 <input v-model.number="form.modelYear" type="number" /></label>
        <label>주행거리 <input v-model.number="form.odometerKm" type="number" /></label>

        <p v-if="warning" class="alert warn">{{ warning }}</p>
        <p v-if="error" class="alert bad">{{ error }}</p>
        <button class="btn" @click="submit">등록</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
label { display: block; margin-bottom: 10px; font-size: 13px; }
input { border: 1px solid var(--line); border-radius: 5px; padding: 7px 10px;
        margin-left: 8px; }
</style>
