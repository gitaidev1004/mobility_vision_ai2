import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

import settlementApi from '@/api/settlementApi'

/**
 * 미정산 내역 상태 저장소.
 *
 * 정산은 두 창구에서 동시에 일어난다. 한쪽이 처리한 건이 다른 쪽 목록에
 * 남아 있으면 같은 건을 두 번 받으려 한다. 서버가 거절하지만(성공 결제가
 * 한 건뿐이라는 제약), 그 전에 목록에서 치워 주는 편이 낫다.
 */
export const useSettlementStore = defineStore('settlement', () => {
  const items = ref([])
  const loading = ref(false)
  const errorMessage = ref('')

  const totalAmount = computed(() =>
    items.value.reduce((sum, item) => sum + item.finalAmount, 0),
  )
  const correctedCount = computed(
    () => items.value.filter((item) => item.plateCorrected).length,
  )

  async function fetchUnpaid() {
    loading.value = true
    errorMessage.value = ''
    try {
      items.value = await settlementApi.unpaid()
    } catch (error) {
      errorMessage.value = error.message
      items.value = []
    } finally {
      loading.value = false
    }
  }

  async function settle(sessionId, amount, method, memo) {
    try {
      await settlementApi.settle({ sessionId, amount, method, memo })
      items.value = items.value.filter((item) => item.sessionId !== sessionId)
    } catch (error) {
      // 다른 창구가 먼저 처리한 경우다. 목록에서 치우고 안내만 남긴다.
      if (error.code === 'ALREADY_SETTLED') {
        items.value = items.value.filter((item) => item.sessionId !== sessionId)
      }
      throw error
    }
  }

  return {
    items,
    loading,
    errorMessage,
    totalAmount,
    correctedCount,
    fetchUnpaid,
    settle,
  }
})
