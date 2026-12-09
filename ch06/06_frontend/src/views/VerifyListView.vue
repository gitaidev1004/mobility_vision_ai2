<script setup>
import { ref, onMounted } from 'vue'

import { useVerifyStore } from '@/stores/verifyStore'
import { vehicleApi } from '@/api/rentalApi'
import { handoverApi } from '@/api/handoverApi'
import PlateCompare from '@/components/PlateCompare.vue'

const verify = useVerifyStore()
const selected = ref(null)
const neighbours = ref([])
const note = ref('')
const operator = ref('영업소-담당')
const message = ref('')

onMounted(() => verify.loadPending())

/**
 * 요청 하나를 연다.
 *
 * 열면서 "번호가 한 글자만 다른 보유 차량"을 함께 불러 둔다. 현장에 서 있는
 * 차가 우리 차고의 다른 차인지부터 확인해야 하기 때문이다. 이 질의를 미리
 * 해 두면 담당자가 명부를 뒤지는 1~2분이 통째로 사라진다.
 */
async function open(item) {
  selected.value = item
  note.value = ''
  message.value = ''
  const { data } = await vehicleApi.neighbours(item.reservedPlate)
  neighbours.value = data
}

async function decide(approved) {
  if (!note.value.trim()) {
    message.value = '판단 근거를 적어야 한다'
    return
  }
  await verify.decide(selected.value.id, approved,
    { operator: operator.value, note: note.value })
  if (approved) {
    // 승인했다고 인수가 끝난 것은 아니다. 승인 뒤 인수를 이어서 진행한다.
    await handoverApi.pickupAfterApproval(selected.value.contractNo, {
      operator: operator.value,
      manualPlate: selected.value.reservedPlate,
    })
  }
  selected.value = null
  await verify.loadPending()
}
</script>

<template>
  <div class="wrap">
    <h1 class="title">차량번호 확인 요청</h1>
    <p class="sub">예약 번호와 인식 번호가 한 글자 다를 때 이 화면으로 온다</p>

    <div class="card">
      <div class="hd">처리 대기 {{ verify.count }}건</div>
      <div class="bd">
        <table class="grid">
          <tr><th>계약</th><th>구분</th><th>예약</th><th>인식</th><th>차이</th><th></th></tr>
          <tr v-for="item in verify.pending" :key="item.id">
            <td class="mono">{{ item.contractNo }}</td>
            <td>{{ item.handoverType === 'PICKUP' ? '인수' : '반납' }}</td>
            <td class="mono">{{ item.reservedPlate }}</td>
            <td class="mono">{{ item.recognizedPlate }}</td>
            <td>{{ item.diffSummary }}</td>
            <td><button class="btn sec" @click="open(item)">열기</button></td>
          </tr>
        </table>
      </div>
    </div>

    <template v-if="selected">
      <PlateCompare
        :reserved="selected.reservedPlate"
        :recognized="selected.recognizedPlate"
        :verdict="selected.verdict"
        :detect-confidence="selected.detectConfidence"
        :ocr-confidence="selected.ocrConfidence"
        :reason="selected.diffSummary" />

      <div class="card" v-if="neighbours.length">
        <div class="hd">번호가 한 글자 다른 보유 차량</div>
        <div class="bd">
          <table class="grid">
            <tr v-for="v in neighbours" :key="v.plateNumber">
              <td class="mono">{{ v.plateNumber }}</td>
              <td>{{ v.modelName }}</td>
              <td>{{ v.statusLabel }}</td>
            </tr>
          </table>
          <p class="hint">
            현장 차량이 이 목록에 있으면 차를 잘못 꺼낸 것이다. 인수를 멈추고
            차량부터 바꾼다.
          </p>
        </div>
      </div>

      <div class="card">
        <div class="hd">판단</div>
        <div class="bd">
          <input v-model="operator" placeholder="담당자" />
          <input v-model="note" class="grow"
                 placeholder="판단 근거 (예: 차대번호 뒤 4자리 7721 일치 확인)" />
          <p v-if="message" class="alert bad">{{ message }}</p>
          <button class="btn" :disabled="verify.busy" @click="decide(true)">
            같은 차량이 맞다 — 인수 진행
          </button>
          <button class="btn dan" :disabled="verify.busy" @click="decide(false)">
            다른 차량이다 — 인수 차단
          </button>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
input { border: 1px solid var(--line); border-radius: 5px; padding: 7px 10px;
        margin: 0 8px 8px 0; }
input.grow { width: 380px; }
.hint { font-size: 12px; color: var(--muted); margin-top: 8px; }
button { margin-right: 8px; }
</style>
