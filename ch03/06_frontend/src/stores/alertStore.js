import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import adminApi from '@/api/adminApi'

/**
 * 미등록 차량 알림 상태.
 *
 * 알림은 관리사무소 화면 여러 곳에서 쓴다. 승인 화면 상단의 배지와
 * 알림 목록 화면이 따로 조회하면 두 숫자가 어긋나 보인다.
 */
export const useAlertStore = defineStore('alert', () => {
  const alerts = ref([])
  const loading = ref(false)
  const errorMessage = ref('')

  const openCount = computed(() => alerts.value.length)
  const unregisteredCount = computed(
    () => alerts.value.filter((a) => a.alertType === 'UNREGISTERED').length)
  const reviewCount = computed(() => alerts.value.filter(
    (a) => ['SIMILAR_PLATE', 'LOW_CONFIDENCE'].includes(a.alertType)).length)

  async function fetchAlerts() {
    loading.value = true
    errorMessage.value = ''
    try {
      alerts.value = await adminApi.alerts()
    } catch (error) {
      errorMessage.value = error.message
      alerts.value = []
    } finally {
      loading.value = false
    }
  }

  async function resolve(alertId, note) {
    await adminApi.resolveAlert(alertId, note)
    alerts.value = alerts.value.filter((a) => a.alertId !== alertId)
  }

  /** 관리자가 고른 후보 번호로 다시 대조한다. */
  async function confirmPlate(alert, plateNumber) {
    const { data } = await adminApi.confirmPlate({
      gateCode: alert.gateCode,
      plateNumber,
      alertId: alert.alertId,
    })
    alerts.value = alerts.value.filter((a) => a.alertId !== alert.alertId)
    return data
  }

  return {
    alerts,
    loading,
    errorMessage,
    openCount,
    unregisteredCount,
    reviewCount,
    fetchAlerts,
    resolve,
    confirmPlate,
  }
})
