import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

import vehicleApi from '@/api/vehicleApi'

/**
 * 차량 목록 상태 저장소(Pinia).
 *
 * 여러 화면이 같은 목록을 보여 줘야 할 때, 각 화면이 따로 조회하면 데이터가
 * 어긋난다. 상태를 한곳에 모아 두면 어느 화면에서 등록해도 목록이 함께
 * 갱신된다.
 */
export const useVehicleStore = defineStore('vehicle', () => {
  // ---- 상태 ----
  const vehicles = ref([])
  const keyword = ref('')
  const loading = ref(false)
  const errorMessage = ref('')

  // ---- 파생 상태 ----
  const total = computed(() => vehicles.value.length)
  const registeredCount = computed(
    () => vehicles.value.filter((v) => v.registered).length,
  )
  const usageSummary = computed(() => {
    const summary = { 자가용: 0, 영업용: 0, 렌터카: 0, '확인 필요': 0 }
    vehicles.value.forEach((v) => {
      const label = v.usageLabel ?? '확인 필요'
      summary[label] = (summary[label] ?? 0) + 1
    })
    return summary
  })

  // ---- 동작 ----
  async function fetchVehicles() {
    loading.value = true
    errorMessage.value = ''
    try {
      vehicles.value = await vehicleApi.search(keyword.value)
    } catch (error) {
      errorMessage.value = error.message
      vehicles.value = []
    } finally {
      loading.value = false
    }
  }

  async function registerVehicle(payload) {
    loading.value = true
    errorMessage.value = ''
    try {
      const { data } = await vehicleApi.register(payload)
      // 목록 맨 앞에 추가하여 즉시 화면에 반영한다.
      vehicles.value = [data, ...vehicles.value]
      return data
    } catch (error) {
      errorMessage.value = error.message
      throw error
    } finally {
      loading.value = false
    }
  }

  async function unregisterVehicle(vehicleId) {
    await vehicleApi.unregister(vehicleId)
    vehicles.value = vehicles.value.map((v) =>
      v.vehicleId === vehicleId ? { ...v, registered: false } : v,
    )
  }

  function setKeyword(value) {
    keyword.value = value
  }

  function clearError() {
    errorMessage.value = ''
  }

  return {
    vehicles,
    keyword,
    loading,
    errorMessage,
    total,
    registeredCount,
    usageSummary,
    fetchVehicles,
    registerVehicle,
    unregisterVehicle,
    setKeyword,
    clearError,
  }
})
