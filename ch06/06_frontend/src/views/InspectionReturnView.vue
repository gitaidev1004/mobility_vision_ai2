<script setup>
import { ref, onMounted } from 'vue'

import { useInspectionStore } from '@/stores/inspectionStore'
import InspectionForm from '@/components/InspectionForm.vue'

const props = defineProps({ contractNo: { type: String, required: true } })
const store = useInspectionStore()
const error = ref('')
const saved = ref(false)

// 반납 점검은 인수 점검을 불러와 기본값으로 깔고 시작한다.
onMounted(() => store.loadPickup(props.contractNo))

async function save() {
  error.value = ''
  try {
    await store.save(props.contractNo, 'RETURN', '영업소-담당')
    saved.value = true
  } catch (e) {
    error.value = e.message
  }
}
</script>

<template>
  <div class="wrap">
    <h1 class="title">반납 점검 입력</h1>
    <p class="sub">
      {{ contractNo }} · 인수 때 값이 미리 채워져 있다. 달라진 항목만 고친다
    </p>

    <InspectionForm :contract-no="contractNo" handover-type="RETURN" />

    <p v-if="error" class="alert bad">{{ error }}</p>
    <button v-if="!saved" class="btn" :disabled="!store.canSave || store.saving"
            @click="save">
      {{ store.saving ? '저장 중…' : '반납 점검 저장하고 비교' }}
    </button>

    <div v-if="store.diff" class="card">
      <div class="hd">인수 ↔ 반납 비교<span class="r">{{ store.diff.summary }}</span></div>
      <div class="bd">
        <div v-if="store.diff.hasNewDamage" class="alert bad">
          신규 손상이 있다. 확인서에 올라가고 고객 서명을 받아야 한다.
        </div>
        <div v-if="store.diff.fuelShortage" class="alert warn">
          연료가 인수 시보다 {{ -store.diff.fuelDelta }}% 모자란다.
        </div>
        <table class="grid">
          <tr><th>항목</th><th>인수</th><th>반납</th><th>판정</th></tr>
          <tr v-for="change in store.diff.changes" :key="change.item">
            <td>{{ change.itemLabel }}</td>
            <td>{{ change.before }}</td>
            <td>{{ change.after }}</td>
            <td>
              <span class="pill" :class="change.kind === 'NEW_DAMAGE' ? 'bad' : 'warn'">
                {{ change.kindLabel }}
              </span>
            </td>
          </tr>
        </table>
      </div>
    </div>
  </div>
</template>

<style scoped>
.hd .r { float: right; font-weight: 400; font-size: 12px; color: var(--muted); }
</style>
