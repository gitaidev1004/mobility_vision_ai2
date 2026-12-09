import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

import { contractApi, dashboardApi } from '@/api/rentalApi'

/**
 * 예약·계약 상태 저장소.
 *
 * 화면 여러 개가 같은 계약을 본다. 인수 화면에서 상태를 바꾸면 목록 화면과
 * 대시보드가 같이 바뀌어야 한다. 그 동기화를 화면끼리 주고받게 두면 금세
 * 꼬이므로, 계약 상태는 이 저장소 하나만 들고 있는다.
 */
export const useContractStore = defineStore('contract', () => {
  const contracts = ref([])
  const current = ref(null)
  const summary = ref({})
  const loading = ref(false)
  const error = ref('')

  const reserved = computed(() =>
    contracts.value.filter((c) => c.status === 'RESERVED'))
  const pickedUp = computed(() =>
    contracts.value.filter((c) => c.status === 'PICKED_UP'))
  const overdueCount = computed(() =>
    contracts.value.filter((c) => c.overdue).length)

  async function load(status = 'RESERVED') {
    loading.value = true
    error.value = ''
    try {
      const { data } = await contractApi.list(status)
      contracts.value = data
    } catch (e) {
      error.value = e.message
    } finally {
      loading.value = false
    }
  }

  async function loadOne(contractNo) {
    loading.value = true
    try {
      const { data } = await contractApi.detail(contractNo)
      current.value = data
      return data
    } finally {
      loading.value = false
    }
  }

  async function loadSummary() {
    const { data } = await dashboardApi.summary()
    summary.value = data
  }

  /**
   * 인수·반납 처리 뒤 목록을 다시 읽지 않고 그 계약만 갈아 끼운다.
   * 목록 전체를 다시 읽으면 담당자가 보던 스크롤 위치가 튄다.
   */
  function replace(updated) {
    const index = contracts.value.findIndex(
      (c) => c.contractNo === updated.contractNo)
    if (index >= 0) contracts.value[index] = updated
    if (current.value?.contractNo === updated.contractNo) current.value = updated
  }

  return { contracts, current, summary, loading, error,
    reserved, pickedUp, overdueCount, load, loadOne, loadSummary, replace }
})
