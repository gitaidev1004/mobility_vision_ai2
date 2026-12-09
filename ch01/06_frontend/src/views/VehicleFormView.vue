<script setup>
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'

import { useVehicleStore } from '@/stores/vehicleStore'

// 차량 등록 화면: 입력 검증과 등록 요청의 기본 패턴을 보여 준다.
const store = useVehicleStore()
const router = useRouter()

const form = reactive({
  plateNumber: '',
  ownerName: '',
  ownerLoginId: '',
  usageType: '',
  modelName: '',
  color: '',
  memo: '',
})

const successMessage = ref('')

// 화면에서도 번호판 형식을 미리 검사해 불필요한 요청을 줄인다.
// 최종 판정은 서버가 다시 수행한다.
const PLATE_PATTERN = /^(\d{2,3}[가-힣]\d{4}|[가-힣]{2}\d{2}[가-힣]\d{4})$/

const normalizedPlate = computed(() =>
  form.plateNumber.replace(/[\s\-_.]/g, '').toUpperCase(),
)

const plateValid = computed(() => PLATE_PATTERN.test(normalizedPlate.value))

const canSubmit = computed(() => plateValid.value && !store.loading)

async function submit() {
  successMessage.value = ''
  store.clearError()
  try {
    const saved = await store.registerVehicle({
      plateNumber: normalizedPlate.value,
      ownerName: form.ownerName || null,
      ownerLoginId: form.ownerLoginId || null,
      usageType: form.usageType || null,
      modelName: form.modelName || null,
      color: form.color || null,
      memo: form.memo || null,
    })
    successMessage.value = `${saved.plateNumber} 차량을 등록했습니다.`
    resetForm()
  } catch {
    // 오류 메시지는 저장소가 보관하므로 여기서는 따로 처리하지 않는다.
  }
}

function resetForm() {
  Object.keys(form).forEach((key) => {
    form[key] = ''
  })
}
</script>

<template>
  <section class="card">
    <h2>차량 등록</h2>

    <p v-if="successMessage" class="message info">{{ successMessage }}</p>
    <p v-if="store.errorMessage" class="message error">{{ store.errorMessage }}</p>

    <div class="field">
      <label>차량번호 *</label>
      <input v-model="form.plateNumber" placeholder="12가3456" />
      <p v-if="form.plateNumber && !plateValid" class="muted">
        형식이 올바르지 않습니다. 예) 12가3456, 123가4567, 서울12가3456
      </p>
      <p v-else-if="plateValid" class="muted">정규화 결과: {{ normalizedPlate }}</p>
    </div>

    <div class="field">
      <label>소유자 이름</label>
      <input v-model="form.ownerName" placeholder="이입주" />
    </div>

    <div class="field">
      <label>소유자 로그인 아이디(선택)</label>
      <input v-model="form.ownerLoginId" placeholder="res101" />
    </div>

    <div class="field">
      <label>사용 구분(생략하면 번호판으로 자동 판정)</label>
      <select v-model="form.usageType">
        <option value="">자동 판정</option>
        <option value="PRIVATE">자가용</option>
        <option value="COMMERCIAL">영업용</option>
        <option value="RENTAL">렌터카</option>
      </select>
    </div>

    <div class="field">
      <label>차종</label>
      <input v-model="form.modelName" placeholder="아반떼" />
    </div>

    <div class="field">
      <label>색상</label>
      <input v-model="form.color" placeholder="흰색" />
    </div>

    <div class="field">
      <label>비고</label>
      <input v-model="form.memo" placeholder="관리사무소 확인 완료" />
    </div>

    <div class="actions">
      <button class="primary" :disabled="!canSubmit" @click="submit">
        {{ store.loading ? '등록 중…' : '등록' }}
      </button>
      <button @click="resetForm">초기화</button>
      <button @click="router.push({ name: 'vehicle-list' })">목록으로</button>
    </div>
  </section>
</template>

<style scoped>
.actions {
  display: flex;
  gap: 8px;
  margin-top: 12px;
}
</style>
