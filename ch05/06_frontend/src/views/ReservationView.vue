<script setup>
import { onMounted, reactive, ref } from 'vue'
import { reservationApi } from '../api/charging'
import { ApiError } from '../api/client'

const rows = ref([])
const message = ref(null)
const error = ref(null)
const form = reactive({
  chargerCode: 'CHG-A-01',
  plateNumber: '',
  reservedFrom: '',
  reservedTo: '',
})

async function load() {
  rows.value = await reservationApi.byCharger(form.chargerCode)
}

onMounted(load)

/**
 * 예약을 만든다.
 *
 * 겹침 오류(409)는 사용자가 고칠 수 있는 문제이므로 빨간 경고가 아니라
 * 안내로 띄운다. 서버가 코드를 따로 돌려주기 때문에 이 구분이 가능하다.
 * HTTP 상태만 보고 분기했다면 "오류가 발생했습니다"밖에 못 보여 준다.
 */
async function submit() {
  error.value = null
  message.value = null
  try {
    const saved = await reservationApi.create({ ...form })
    message.value = `${saved.chargerCode} ${saved.plateNumber} 예약을 등록했다.`
    await load()
  } catch (err) {
    if (err instanceof ApiError && err.code === 'RESERVATION_OVERLAP') {
      error.value = '그 시간에는 이미 예약이 있다. 다른 시간을 고른다.'
    } else {
      error.value = err.message
    }
  }
}

async function cancel(row) {
  await reservationApi.cancel(row.reservationId, '관리자 취소')
  await load()
}
</script>

<template>
  <div class="wrap">
    <h1>충전 예약</h1>
    <p class="sub">충전기별 예약 등록과 목록</p>

    <div v-if="message" class="banner warn">{{ message }}</div>
    <div v-if="error" class="banner bad">{{ error }}</div>

    <div class="card">
      <div class="hd">예약 등록</div>
      <div class="bd">
        <form @submit.prevent="submit">
          <label>충전기 <input v-model="form.chargerCode" /></label>
          <label>차량번호 <input v-model="form.plateNumber" placeholder="12가3456" /></label>
          <label>시작 <input v-model="form.reservedFrom" type="datetime-local" /></label>
          <label>종료 <input v-model="form.reservedTo" type="datetime-local" /></label>
          <button class="btn" type="submit">예약</button>
        </form>
        <p class="note">예약은 최대 4시간까지 가능하다. 겹치는 시간은 등록되지 않는다.</p>
      </div>
    </div>

    <div class="card">
      <div class="hd">예약 목록<span class="r">{{ rows.length }}건</span></div>
      <div class="bd">
        <table class="grid">
          <thead>
            <tr><th>충전기</th><th>차량번호</th><th>소유자</th><th>시작</th><th>종료</th><th>상태</th><th></th></tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="row.reservationId">
              <td>{{ row.chargerCode }}</td>
              <td class="mono">{{ row.plateNumber }}</td>
              <td>{{ row.ownerName }}</td>
              <td>{{ row.reservedFrom?.slice(11, 16) }}</td>
              <td>{{ row.reservedTo?.slice(11, 16) }}</td>
              <td><span class="pill info">{{ row.statusLabel }}</span></td>
              <td>
                <button class="btn sec" @click="cancel(row)">취소</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<style scoped>
h1 { font-size: 18px; }
.sub { color: #6b7280; font-size: 12px; margin-bottom: 12px; }
.hd .r { float: right; font-weight: 400; color: #6b7280; font-size: 12px; }
label { margin-right: 10px; font-size: 13px; }
input { border: 1px solid #d1d5db; border-radius: 4px; padding: 5px 7px; }
.note { font-size: 12px; color: #6b7280; margin-top: 8px; }
.mono { font-family: monospace; }
</style>
