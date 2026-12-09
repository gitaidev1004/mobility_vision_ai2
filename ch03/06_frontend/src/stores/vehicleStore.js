import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import vehicleApi from '@/api/vehicleApi'

/** 입주민 차량 목록 상태. */
export const useVehicleStore = defineStore('vehicle', () => {
  const vehicles = ref([])
  const loading = ref(false)
  const errorMessage = ref('')
  const quota = ref(2)

  const activeCount = computed(
    () => vehicles.value.filter((v) => v.status === 'ACTIVE').length)
  const remaining = computed(() => Math.max(0, quota.value - activeCount.value))
  const canRegister = computed(() => remaining.value > 0)

  async function fetchVehicles() {
    loading.value = true
    errorMessage.value = ''
    try {
      vehicles.value = await vehicleApi.listMine()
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
      vehicles.value = [data, ...vehicles.value]
      return data
    } catch (error) {
      errorMessage.value = error.message
      throw error
    } finally {
      loading.value = false
    }
  }

  async function removeVehicle(vehicleId) {
    await vehicleApi.remove(vehicleId)
    vehicles.value = vehicles.value.filter((v) => v.vehicleId !== vehicleId)
  }

  function setQuota(value) {
    quota.value = value ?? 2
  }

  return {
    vehicles,
    loading,
    errorMessage,
    quota,
    activeCount,
    remaining,
    canRegister,
    fetchVehicles,
    registerVehicle,
    removeVehicle,
    setQuota,
  }
})
