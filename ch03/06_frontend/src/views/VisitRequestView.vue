<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'

import { useVisitStore } from '@/stores/visitStore'

// 방문 예약 신청 화면.
const store = useVisitStore()
const router = useRouter()

const form = ref({
  plateNumber: '',
  visitorName: '',
  purpose: '',
  visitFrom: '',
  visitTo: '',
})

/**
 * 차량번호를 입력하는 즉시 정규화한다.
 *
 * 서버도 정규화하지만, 화면에서 먼저 보여 주면 사용자가 '내가 친 것과
 * 다르게 저장되었다'고 당황하는 일이 없다. 한글은 건드리지 않고 공백과
 * 하이픈만 지운다. 숫자 자리의 알파벳 치환은 서버에 맡긴다. 화면에서
 * 'O'를 '0'으로 바꿔 버리면 사용자가 고칠 방법이 없어진다.
 */
const normalizedPlate = computed(() =>
  form.value.plateNumber.replace(/[\s-]/g, ''))

/** 비어 있거나 순서가 뒤집힌 시간은 눌러 보기 전에 막는다. */
const windowError = computed(() => {
  const { visitFrom, visitTo } = form.value
  if (!visitFrom || !visitTo) return ''
  if (visitTo <= visitFrom) return '방문 종료 시각이 시작 시각보다 뒤여야 합니다.'
  const hours = (new Date(visitTo) - new Date(visitFrom)) / 3600000
  if (hours > 12) return '한 번에 12시간을 넘겨 예약할 수 없습니다.'
  return ''
})

const canSubmit = computed(() =>
  normalizedPlate.value.length >= 7 &&
  form.value.visitFrom &&
  form.value.visitTo &&
  !windowError.value &&
  !store.loading)

async function handleSubmit() {
  store.clearError()
  try {
    const created = await store.createVisit({
      plateNumber: normalizedPlate.value,
      visitorName: form.value.visitorName || null,
      purpose: form.value.purpose || null,
      // datetime-local 은 시간대가 없는 값을 준다. Date 로 감싸 ISO 로
      // 바꾸면 브라우저의 시간대가 붙어 서버의 OffsetDateTime 과 맞는다.
      visitFrom: new Date(form.value.visitFrom).toISOString(),
      visitTo: new Date(form.value.visitTo).toISOString(),
    })
    router.push({ name: 'visit-detail', params: { visitId: created.visitId } })
  } catch (error) {
    // 오류 메시지는 저장소가 들고 있다. 중복 예약이면 서버가 보낸
    // '같은 차량으로 겹치는 시간에 이미 예약이 있습니다'가 그대로 뜬다.
  }
}
</script>

<template>
  <section class="card">
    <h2>방문 차량 예약 신청</h2>
    <p class="muted">
      방문 차량번호와 예정 시간을 적어 주세요. 관리사무소가 승인하면
      예정 시간 앞뒤 30분까지 자동으로 입차됩니다.
    </p>

    <form @submit.prevent="handleSubmit">
      <label>
        방문 차량번호
        <input
          v-model.trim="form.plateNumber"
          placeholder="12가3456"
          maxlength="20"
          required
        />
        <small v-if="normalizedPlate" class="muted">
          저장될 형식: <span class="mono">{{ normalizedPlate }}</span>
        </small>
      </label>

      <label>
        방문자 이름 <small class="muted">(선택)</small>
        <input v-model.trim="form.visitorName" maxlength="50" />
      </label>

      <label>
        방문 목적 <small class="muted">(선택)</small>
        <input v-model.trim="form.purpose" maxlength="100" placeholder="집들이" />
      </label>

      <div class="half">
        <label>
          방문 시작
          <input v-model="form.visitFrom" type="datetime-local" required />
        </label>
        <label>
          방문 종료
          <input v-model="form.visitTo" type="datetime-local" required />
        </label>
      </div>

      <p v-if="windowError" class="message error">{{ windowError }}</p>
      <p v-if="store.errorMessage" class="message error">{{ store.errorMessage }}</p>

      <button type="submit" :disabled="!canSubmit">
        {{ store.loading ? '신청 중…' : '예약 신청' }}
      </button>
    </form>
  </section>
</template>
