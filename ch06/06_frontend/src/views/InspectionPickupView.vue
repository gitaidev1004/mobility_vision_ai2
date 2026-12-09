<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'

import { useInspectionStore } from '@/stores/inspectionStore'
import InspectionForm from '@/components/InspectionForm.vue'

const props = defineProps({ contractNo: { type: String, required: true } })
const router = useRouter()
const store = useInspectionStore()
const error = ref('')

async function save() {
  error.value = ''
  try {
    await store.save(props.contractNo, 'PICKUP', '영업소-담당')
    router.push(`/contracts/${props.contractNo}/history`)
  } catch (e) {
    error.value = e.message
  }
}
</script>

<template>
  <div class="wrap">
    <h1 class="title">인수 점검 입력</h1>
    <p class="sub">
      {{ contractNo }} · 지금 적어 둔 상태가 반납 때 비교 기준이 된다
    </p>

    <InspectionForm :contract-no="contractNo" handover-type="PICKUP" />

    <p v-if="error" class="alert bad">{{ error }}</p>
    <button class="btn" :disabled="!store.canSave || store.saving" @click="save">
      {{ store.saving ? '저장 중…' : '인수 점검 저장' }}
    </button>
  </div>
</template>
