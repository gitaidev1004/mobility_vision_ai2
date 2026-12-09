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
const result = ref(null)
const error = ref('')
const busy = ref(false)

onMounted(() => store.loadOne(props.contractNo))

async function submit() {
  busy.value = true
  error.value = ''
  try {
    const request = { operator: '영업소-담당' }
    const { data } = file.value
      ? await handoverApi.returnWithPhoto(props.contractNo, request, file.value)
      : await handoverApi.returnManual(props.contractNo,
          { ...request, manualPlate: store.current.plateNumber })
    result.value = data
    if (data.nextAction === 'PROCEED') {
      router.push(`/contracts/${props.contractNo}/return/inspection`)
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
    <h1 class="title">차량 반납 처리</h1>
    <p class="sub">
      {{ contractNo }} · 빌려 간 차와 돌아온 차가 같은지 여기서 한 번 더 본다
    </p>

    <div class="card">
      <div class="bd">
        <input type="file" accept="image/*" capture="environment"
               @change="file = $event.target.files?.[0] ?? null" />
        <button class="btn" :disabled="busy" @click="submit">
          {{ busy ? '처리 중…' : '반납 처리' }}
        </button>
      </div>
    </div>

    <p v-if="error" class="alert bad">{{ error }}</p>

    <PlateCompare v-if="result"
      :reserved="result.reservedPlate" :recognized="result.recognizedPlate"
      :verdict="result.verdict" :detect-confidence="result.detectConfidence"
      :ocr-confidence="result.ocrConfidence" :reason="result.message" />
  </div>
</template>
