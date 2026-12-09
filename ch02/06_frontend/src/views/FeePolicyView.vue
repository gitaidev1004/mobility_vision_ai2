<script setup>
import { onMounted, ref, watch } from 'vue'

import feeApi from '@/api/feeApi'

/**
 * 요금·할인 정책 설정 화면.
 *
 * 값을 바꾸면 저장 전에 대표 구간 금액이 즉시 다시 계산된다. 요금표를 바꿀
 * 때 가장 많이 놓치는 것이 짧은 주차다. 시간당 요금만 보고 올렸다가 10분
 * 주차 요금이 두 배가 되는 일이 흔하다. 표로 보여 주면 저장 전에 알아챈다.
 */
const policy = ref({
  policyName: '기본 요금제',
  baseMinutes: 30,
  baseFee: 1000,
  unitMinutes: 10,
  unitFee: 500,
  dailyCap: 20000,
  freeMinutes: 10,
})

const simulation = ref([])
const message = ref('')
const errorMessage = ref('')
const saving = ref(false)

const FIELDS = [
  { key: 'baseMinutes', label: '기본 시간(분)' },
  { key: 'baseFee', label: '기본 요금(원)' },
  { key: 'unitMinutes', label: '추가 단위(분)' },
  { key: 'unitFee', label: '추가 요금(원)' },
  { key: 'dailyCap', label: '일 상한(원)' },
  { key: 'freeMinutes', label: '무료 시간(분)' },
]

function label(minutes) {
  if (minutes < 60) return `${minutes}분`
  if (minutes < 1440) return `${minutes / 60}시간`
  return `${minutes / 1440}일`
}

async function simulate() {
  try {
    simulation.value = await feeApi.simulate(policy.value)
    errorMessage.value = ''
  } catch (error) {
    errorMessage.value = error.message
  }
}

async function load() {
  try {
    const active = await feeApi.active()
    policy.value = { ...policy.value, ...active }
    await simulate()
  } catch (error) {
    errorMessage.value = error.message
  }
}

async function save() {
  saving.value = true
  message.value = ''
  errorMessage.value = ''
  try {
    await feeApi.replace(policy.value)
    message.value = '요금 정책을 변경했습니다. 기존 정책은 기록으로 남습니다.'
  } catch (error) {
    errorMessage.value = error.message
  } finally {
    saving.value = false
  }
}

// 입력이 바뀔 때마다 미리 계산을 다시 부른다. deep 을 켜야 객체 안쪽
// 필드 변화까지 감지한다.
watch(policy, simulate, { deep: true })

onMounted(load)
</script>

<template>
  <div class="wrap">
    <h1 class="title">요금·할인 정책</h1>
    <p class="subtitle">
      값을 바꾸면 아래 표가 즉시 다시 계산된다. 저장해야 실제로 적용된다.
    </p>

    <p v-if="errorMessage" class="alert err">{{ errorMessage }}</p>
    <p v-if="message" class="alert ok">{{ message }}</p>

    <div class="card">
      <div class="head">기본 요금 정책</div>
      <div class="body">
        <div class="fields">
          <div v-for="field in FIELDS" :key="field.key" class="field-box">
            <label class="lab">{{ field.label }}</label>
            <input
              v-model.number="policy[field.key]"
              type="number"
              min="0"
              class="field"
            />
          </div>
        </div>
        <button class="btn" :disabled="saving" @click="save">
          {{ saving ? '저장 중…' : '정책 저장' }}
        </button>
      </div>
    </div>

    <div class="card">
      <div class="head">
        대표 구간 미리 계산
        <span class="right">할인 미적용 기준</span>
      </div>
      <div class="body">
        <table class="grid">
          <tr>
            <th>주차 시간</th>
            <th class="num">요금</th>
          </tr>
          <tr v-for="row in simulation" :key="row[0]">
            <td>{{ label(row[0]) }}</td>
            <td class="num">{{ row[1].toLocaleString() }}원</td>
          </tr>
        </table>
        <p class="hint">
          무료 시간이 {{ policy.freeMinutes }}분이므로 그 이내는 0원이다.
          일 상한은 24시간마다 다시 적용되므로, 이틀 주차는 상한의 두 배까지
          오를 수 있다.
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.fields { display: flex; flex-wrap: wrap; gap: 12px; margin-bottom: 14px; }
.field-box { width: 150px; }
.field { width: 100%; }
.right { float: right; font-weight: 400; font-size: 12px; color: #6b7280; }
.hint { font-size: 12px; color: #6b7280; margin-top: 10px; }
</style>
