import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { stationApi, overstayApi } from '../api/charging'

/**
 * 충전 현황 상태 저장소.
 *
 * 폴링을 저장소에 둔 이유가 있다. 화면 컴포넌트에 setInterval 을 두면
 * 화면을 옮길 때마다 타이머가 새로 생기고, 이전 타이머가 남아 있으면
 * 같은 요청이 두 배로 나간다. 저장소 한 곳에서만 돌리면 화면이 몇 개든
 * 요청은 한 줄기다.
 *
 * lastError 와 lastSyncedAt 을 함께 들고 있는 것도 중요하다. 통신이
 * 끊겼을 때 화면이 옛날 값을 그대로 보여 주면 관리자는 그것이 현재
 * 상태라고 믿는다. 언제 받은 값인지 화면에 같이 띄워야 한다.
 */
export const useChargingStore = defineStore('charging', () => {
  const stationCode = ref('ST-001')
  const chargers = ref([])
  const staleChargers = ref([])
  const reviewItems = ref([])
  const loading = ref(false)
  const lastError = ref(null)
  const lastSyncedAt = ref(null)

  let timer = null

  const total = computed(() => chargers.value.length)
  const charging = computed(
    () => chargers.value.filter((c) => c.state === 'CHARGING').length
  )
  const available = computed(
    () => chargers.value.filter((c) => c.state === 'AVAILABLE').length
  )
  const finishing = computed(
    () => chargers.value.filter((c) => c.state === 'FINISHING').length
  )
  const faulted = computed(
    () => chargers.value.filter((c) => c.state === 'FAULTED').length
  )
  const candidates = computed(
    () => chargers.value.filter((c) => c.verdict === 'CANDIDATE' || c.verdict === 'CONFIRMED')
  )
  const unknowns = computed(() => chargers.value.filter((c) => c.verdict === 'UNKNOWN'))

  /** 받은 값이 얼마나 오래됐는지(초). 화면에 그대로 띄운다. */
  const staleSeconds = computed(() => {
    if (!lastSyncedAt.value) return null
    return Math.floor((Date.now() - lastSyncedAt.value) / 1000)
  })

  async function refresh() {
    loading.value = true
    try {
      const [cards, stale, review] = await Promise.all([
        stationApi.dashboard(stationCode.value),
        stationApi.staleChargers(10),
        overstayApi.review(24),
      ])
      chargers.value = cards
      staleChargers.value = stale
      reviewItems.value = review
      lastSyncedAt.value = Date.now()
      lastError.value = null
    } catch (err) {
      // 실패해도 이전 값을 지우지 않는다. 지우면 화면이 통째로 비어
      // 관리자가 "충전기가 다 사라졌다"고 오해한다. 대신 오류를 띄우고
      // 값이 언제 것인지 함께 보여 준다.
      lastError.value = err.message ?? '현황을 가져오지 못했습니다.'
    } finally {
      loading.value = false
    }
  }

  function startPolling(intervalMs = 5000) {
    stopPolling()
    refresh()
    timer = setInterval(refresh, intervalMs)
  }

  function stopPolling() {
    if (timer) {
      clearInterval(timer)
      timer = null
    }
  }

  async function syncNow() {
    await stationApi.sync()
    await refresh()
  }

  return {
    stationCode,
    chargers,
    staleChargers,
    reviewItems,
    loading,
    lastError,
    lastSyncedAt,
    staleSeconds,
    total,
    charging,
    available,
    finishing,
    faulted,
    candidates,
    unknowns,
    refresh,
    startPolling,
    stopPolling,
    syncNow,
  }
})
