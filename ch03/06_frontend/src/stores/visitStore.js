import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import visitApi from '@/api/visitApi'

/**
 * 방문 예약 목록 상태.
 *
 * 신청 화면에서 예약을 걸면 목록 화면도 함께 갱신되어야 한다. 화면마다
 * 따로 조회하면 신청 직후 목록으로 넘어갔을 때 방금 건 예약이 보이지
 * 않아 사용자는 실패한 줄 안다.
 */
export const useVisitStore = defineStore('visit', () => {
  const visits = ref([])
  const loading = ref(false)
  const errorMessage = ref('')
  const filter = ref({ plateNumber: '', status: '', from: '', to: '' })

  const upcoming = computed(() =>
    visits.value.filter((v) => ['REQUESTED', 'APPROVED'].includes(v.status)))
  const waitingCount = computed(
    () => visits.value.filter((v) => v.status === 'REQUESTED').length)
  const approvedCount = computed(
    () => visits.value.filter((v) => v.status === 'APPROVED').length)
  const enteredCount = computed(
    () => visits.value.filter((v) => ['ENTERED', 'COMPLETED'].includes(v.status)).length)

  async function fetchVisits(params = {}) {
    loading.value = true
    errorMessage.value = ''
    try {
      visits.value = await visitApi.search(cleanParams(params))
    } catch (error) {
      errorMessage.value = error.message
      visits.value = []
    } finally {
      loading.value = false
    }
  }

  async function fetchHistory() {
    loading.value = true
    errorMessage.value = ''
    try {
      visits.value = await visitApi.history(cleanParams(filter.value))
    } catch (error) {
      errorMessage.value = error.message
      visits.value = []
    } finally {
      loading.value = false
    }
  }

  async function createVisit(payload) {
    loading.value = true
    errorMessage.value = ''
    try {
      const { data } = await visitApi.create(payload)
      visits.value = [data, ...visits.value]
      return data
    } catch (error) {
      errorMessage.value = error.message
      throw error
    } finally {
      loading.value = false
    }
  }

  async function cancelVisit(visitId) {
    const { data } = await visitApi.cancel(visitId)
    visits.value = visits.value.map((v) => (v.visitId === visitId ? data : v))
    return data
  }

  /** 빈 문자열은 조건에서 뺀다. 그대로 보내면 서버가 빈 값으로 거른다. */
  function cleanParams(params) {
    return Object.fromEntries(
      Object.entries(params).filter(([, value]) => value !== '' && value != null))
  }

  function clearError() {
    errorMessage.value = ''
  }

  return {
    visits,
    loading,
    errorMessage,
    filter,
    upcoming,
    waitingCount,
    approvedCount,
    enteredCount,
    fetchVisits,
    fetchHistory,
    createVisit,
    cancelVisit,
    clearError,
  }
})
