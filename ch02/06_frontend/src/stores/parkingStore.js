import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

import parkingApi from '@/api/parkingApi'

/**
 * 주차 현황 상태 저장소.
 *
 * 대시보드, 이벤트 목록, 상세 화면이 같은 데이터를 본다. 화면마다 따로
 * 조회하면 같은 순간에 서로 다른 숫자가 떠 있게 된다. 특히 자동 갱신이
 * 걸린 화면에서는 어긋남이 눈에 띈다.
 *
 * 자동 갱신 타이머를 저장소가 들고 있는 것도 의도다. 화면이 각자 타이머를
 * 걸면, 화면을 옮길 때 이전 타이머가 남아 호출이 두 배로 늘어난다. 저장소에
 * 하나만 두고 참조 수를 세어 마지막 화면이 떠날 때 끈다.
 */
export const useParkingStore = defineStore('parking', () => {
  // ---- 상태 ----
  const summary = ref(null)
  const events = ref([])
  const parked = ref([])
  const loading = ref(false)
  const errorMessage = ref('')
  const lastUpdated = ref(null)

  let timer = null
  let watchers = 0

  // ---- 파생 상태 ----
  const occupancyRate = computed(() => summary.value?.occupancyRate ?? 0)
  const unpaidCount = computed(() => summary.value?.unpaidCount ?? 0)

  /** 확인이 필요한 이벤트만 추린다. 관리자가 가장 먼저 보는 목록이다. */
  const needsAttention = computed(() =>
    events.value.filter((item) => item.plateCorrected || item.memo),
  )

  /** 인식 품질 요약. 자동 처리 비율이 떨어지면 카메라를 점검해야 한다. */
  const autoRate = computed(() => {
    const s = summary.value
    if (!s) return 0
    const total = s.autoCount + s.reviewCount + s.retakeCount
    return total === 0 ? 0 : Math.round((s.autoCount / total) * 1000) / 10
  })

  // ---- 동작 ----
  async function refresh() {
    loading.value = true
    errorMessage.value = ''
    try {
      // 세 요청을 동시에 보낸다. 차례로 기다리면 갱신 주기보다 오래 걸린다.
      const [summaryData, eventData, parkedData] = await Promise.all([
        parkingApi.summary(),
        parkingApi.recent(20),
        parkingApi.parked(),
      ])
      summary.value = summaryData
      events.value = eventData
      parked.value = parkedData
      lastUpdated.value = new Date()
    } catch (error) {
      errorMessage.value = error.message
    } finally {
      loading.value = false
    }
  }

  /** 자동 갱신을 시작한다. 여러 화면이 불러도 타이머는 하나만 돈다. */
  function startAutoRefresh() {
    watchers += 1
    if (timer !== null) return
    const interval = Number(import.meta.env.VITE_REFRESH_INTERVAL ?? 10000)
    refresh()
    timer = setInterval(refresh, interval)
  }

  function stopAutoRefresh() {
    watchers = Math.max(0, watchers - 1)
    if (watchers === 0 && timer !== null) {
      clearInterval(timer)
      timer = null
    }
  }

  async function enter(plateNumber) {
    const saved = await parkingApi.enter(plateNumber)
    await refresh()
    return saved
  }

  async function exit(plateNumber, discountCodes = []) {
    const saved = await parkingApi.exit(plateNumber, { discountCodes })
    await refresh()
    return saved
  }

  async function correctPlate(sessionId, plateNumber, reason) {
    const saved = await parkingApi.correctPlate(sessionId, plateNumber, reason)
    // 목록에서 그 줄만 갈아 끼운다. 전체를 다시 불러오면 스크롤이 튄다.
    events.value = events.value.map((item) =>
      item.sessionId === sessionId ? { ...item, ...saved } : item,
    )
    return saved
  }

  function clearError() {
    errorMessage.value = ''
  }

  return {
    summary,
    events,
    parked,
    loading,
    errorMessage,
    lastUpdated,
    occupancyRate,
    unpaidCount,
    needsAttention,
    autoRate,
    refresh,
    startAutoRefresh,
    stopAutoRefresh,
    enter,
    exit,
    correctPlate,
    clearError,
  }
})
