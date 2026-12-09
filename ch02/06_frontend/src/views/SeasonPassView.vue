<script setup>
import { onMounted, ref } from 'vue'

import StatusPill from '@/components/StatusPill.vue'
import passApi from '@/api/passApi'

/**
 * 정기권 등록·수정·만료 관리 화면.
 *
 * 기간이 겹치면 서버가 거절한다. 거절 사유에 기존 정기권의 기간이 담겨
 * 오므로, 그 메시지를 그대로 보여 주는 것만으로 운영자가 무엇을 고쳐야
 * 할지 알 수 있다. 화면에서 따로 겹침 검사를 흉내 내지 않는다.
 */
const passes = ref([])
const form = ref({
  plateNumber: '',
  holderName: '',
  startsOn: '',
  endsOn: '',
  price: 120000,
})
const loading = ref(false)
const message = ref('')
const errorMessage = ref('')

async function load() {
  loading.value = true
  try {
    passes.value = await passApi.list()
    errorMessage.value = ''
  } catch (error) {
    errorMessage.value = error.message
  } finally {
    loading.value = false
  }
}

async function issue() {
  message.value = ''
  errorMessage.value = ''
  try {
    await passApi.issue(form.value)
    message.value = '정기권을 등록했습니다.'
    form.value.plateNumber = ''
    form.value.holderName = ''
    await load()
  } catch (error) {
    errorMessage.value = error.message
  }
}

async function cancel(pass) {
  if (!window.confirm(`${pass.plateNumber} 정기권을 해지하시겠습니까?`)) return
  try {
    await passApi.cancel(pass.passId, '관리자 해지')
    await load()
  } catch (error) {
    errorMessage.value = error.message
  }
}

/** 만료가 임박한 정기권을 눈에 띄게 한다. */
function tone(pass) {
  if (pass.status !== 'ACTIVE') return 'gray'
  return pass.remainingDays <= 7 ? 'warn' : 'ok'
}

onMounted(load)
</script>

<template>
  <div class="wrap">
    <h1 class="title">정기권 관리</h1>
    <p class="subtitle">
      같은 차량의 정기권 기간은 겹칠 수 없다. 연장은 새로 발급하지 말고
      기존 정기권의 종료일을 늘린다.
    </p>

    <p v-if="errorMessage" class="alert err">{{ errorMessage }}</p>
    <p v-if="message" class="alert ok">{{ message }}</p>

    <div class="card">
      <div class="head">정기권 등록</div>
      <div class="body">
        <div class="fields">
          <div>
            <label class="lab">차량번호</label>
            <input v-model="form.plateNumber" class="field mono" placeholder="12가3456" />
          </div>
          <div>
            <label class="lab">소유자</label>
            <input v-model="form.holderName" class="field" />
          </div>
          <div>
            <label class="lab">시작일</label>
            <input v-model="form.startsOn" type="date" class="field" />
          </div>
          <div>
            <label class="lab">종료일</label>
            <input v-model="form.endsOn" type="date" class="field" />
          </div>
          <div>
            <label class="lab">금액(원)</label>
            <input v-model.number="form.price" type="number" class="field" />
          </div>
          <button class="btn" @click="issue">등록</button>
        </div>
      </div>
    </div>

    <div class="card">
      <div class="head">
        정기권 목록
        <span class="right">{{ passes.length }}건</span>
      </div>
      <div class="body">
        <table class="grid">
          <tr>
            <th>차량번호</th>
            <th>소유자</th>
            <th>기간</th>
            <th class="num">남은 일수</th>
            <th class="num">금액</th>
            <th>상태</th>
            <th></th>
          </tr>
          <tr v-for="pass in passes" :key="pass.passId">
            <td class="mono">{{ pass.plateNumber }}</td>
            <td>{{ pass.holderName }}</td>
            <td>{{ pass.startsOn }} ~ {{ pass.endsOn }}</td>
            <td class="num">
              <span :class="['pill', tone(pass)]">{{ pass.remainingDays }}일</span>
            </td>
            <td class="num">{{ pass.price.toLocaleString() }}원</td>
            <td><StatusPill :value="pass.status" /></td>
            <td>
              <button
                v-if="pass.status === 'ACTIVE'"
                class="btn sec"
                @click="cancel(pass)"
              >
                해지
              </button>
            </td>
          </tr>
          <tr v-if="passes.length === 0 && !loading">
            <td colspan="7" class="empty">등록된 정기권이 없습니다.</td>
          </tr>
        </table>
      </div>
    </div>
  </div>
</template>

<style scoped>
.fields { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-end; }
.right { float: right; font-weight: 400; font-size: 12px; color: #6b7280; }
.empty { text-align: center; color: #9ca3af; padding: 20px; }
</style>
