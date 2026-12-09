<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'

import { handoverApi } from '@/api/handoverApi'
import { useContractStore } from '@/stores/contractStore'
import PlateCompare from '@/components/PlateCompare.vue'

const props = defineProps({ contractNo: { type: String, required: true } })
const router = useRouter()
const store = useContractStore()

const file = ref(null)
const operator = ref('영업소-담당')
const manualPlate = ref('')
const result = ref(null)
const error = ref('')
const busy = ref(false)

onMounted(() => store.loadOne(props.contractNo))

function pick(event) {
  file.value = event.target.files?.[0] ?? null
}

/**
 * 인수 처리.
 *
 * 응답의 nextAction 하나만 보고 화면을 움직인다. 판정 문자열을 보고 화면이
 * 다시 분기하면, 서버 규칙이 바뀔 때 화면도 같이 고쳐야 한다.
 */
async function submit() {
  busy.value = true
  error.value = ''
  try {
    const request = { operator: operator.value, manualPlate: manualPlate.value }
    const { data } = file.value
      ? await handoverApi.pickupWithPhoto(props.contractNo, request, file.value)
      : await handoverApi.pickupManual(props.contractNo, request)
    result.value = data
    if (data.nextAction === 'PROCEED') {
      await store.loadOne(props.contractNo)
      router.push(`/contracts/${props.contractNo}/pickup/inspection`)
    }
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="wrap">
    <h1 class="title">차량 인수 처리</h1>
    <p class="sub">{{ contractNo }} · {{ store.current?.modelName }}</p>

    <div class="card">
      <div class="hd">예약 정보</div>
      <div class="bd">
        <table class="grid">
          <tr><th>예약 차량번호</th>
              <td class="mono">{{ store.current?.plateNumber }}</td></tr>
          <tr><th>고객</th><td>{{ store.current?.customerName }}</td></tr>
          <tr><th>대여 기간</th>
              <td>{{ store.current?.rentFrom }} ~ {{ store.current?.rentTo }}</td></tr>
        </table>
      </div>
    </div>

    <div class="card">
      <div class="hd">차량 뒷면 촬영</div>
      <div class="bd">
        <input type="file" accept="image/*" capture="environment" @change="pick" />
        <p class="hint">
          AI 서버가 멈췄을 때만 번호를 직접 입력한다. 직접 입력한 건은
          이력에 '담당자 확인'으로 남는다.
        </p>
        <input v-model="manualPlate" class="mono" placeholder="수기 입력(예: 34허1721)" />
        <input v-model="operator" placeholder="담당자" />
        <button class="btn" :disabled="busy" @click="submit">
          {{ busy ? '처리 중…' : '인수 처리' }}
        </button>
      </div>
    </div>

    <p v-if="error" class="alert bad">{{ error }}</p>

    <PlateCompare
      v-if="result"
      :reserved="result.reservedPlate"
      :recognized="result.recognizedPlate"
      :verdict="result.verdict"
      :detect-confidence="result.detectConfidence"
      :ocr-confidence="result.ocrConfidence"
      :reason="result.message" />

    <div v-if="result?.nextAction === 'REVIEW'" class="alert warn">
      확인 요청 {{ result.verificationId }}번이 만들어졌다.
      <RouterLink to="/verifications">확인 요청 화면</RouterLink>에서 처리한다.
    </div>
    <div v-if="result?.nextAction === 'BLOCK'" class="alert bad">
      예약 차량과 다른 차량이다. 차량을 다시 확인한다.
    </div>
    <div v-if="result?.nextAction === 'RETAKE'" class="alert warn">
      번호판을 읽지 못했다. 차량 뒤 3미터 안에서 다시 촬영한다.
    </div>
  </div>
</template>

<style scoped>
.hint { font-size: 12px; color: var(--muted); margin: 8px 0; }
input { border: 1px solid var(--line); border-radius: 5px; padding: 7px 10px;
        margin-right: 8px; }
</style>
