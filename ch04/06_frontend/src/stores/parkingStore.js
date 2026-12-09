import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import occupancyApi from '@/api/occupancyApi'

const REFRESH_MS = Number(import.meta.env.VITE_REFRESH_MS ?? 6000)
const STALE_MS = Number(import.meta.env.VITE_STALE_MS ?? 20000)

/**
 * 주차 현황 상태 저장소.
 *
 * 화면 여럿이 같은 숫자를 보여 줘야 한다. 대시보드의 "잔여 23면"과 안내
 * 페이지의 "23면 남음"이 다르면, 둘 중 어느 쪽도 믿을 수 없게 된다.
 * 호출을 한곳으로 모으고 결과를 공유하면 어긋날 수가 없다.
 *
 * 이 저장소의 두 번째 일은 **데이터의 나이를 재는 것**이다. 실시간 안내
 * 화면에서 가장 위험한 상태는 틀린 숫자가 아니라, 멈춘 숫자를 지금 값인
 * 것처럼 보여 주는 것이다. 마지막 갱신 시각을 들고 있다가 일정 시간이
 * 지나면 화면이 스스로 '지연'을 띄우게 한다(4.6 (10)).
 */
export const useParkingStore = defineStore('parking', () => {
  // ---- 상태 ----
  const lotId = ref(1)
  const summary = ref(null)
  const loading = ref(false)
  const errorMessage = ref('')
  const updatedAt = ref(null)
  const now = ref(Date.now())
  const consecutiveErrors = ref(0)

  let timer = null
  let clock = null

  // ---- 파생 상태 ----
  const floors = computed(() => summary.value?.floors ?? [])
  const byType = computed(() => summary.value?.byType ?? [])
  const totalFree = computed(() => summary.value?.free ?? 0)
  const occupancyRate = computed(() => summary.value?.rate ?? 0)

  /** 마지막 갱신으로부터 흐른 시간(ms). */
  const ageMs = computed(() =>
    updatedAt.value ? now.value - updatedAt.value : Number.POSITIVE_INFINITY,
  )

  /** 데이터가 오래됐는가. 화면이 '지연' 배지를 띄우는 근거다. */
  const stale = computed(() => ageMs.value > STALE_MS)

  /** '몇 초 전' 표기. 숫자 옆에 늘 붙여 둔다. */
  const ageLabel = computed(() => {
    if (!updatedAt.value) return '아직 받지 못함'
    const seconds = Math.floor(ageMs.value / 1000)
    if (seconds < 5) return '방금'
    if (seconds < 60) return `${seconds}초 전`
    return `${Math.floor(seconds / 60)}분 전`
  })

  /**
   * 안내에 쓸 수 있는 상태인가.
   *
   * 보류 면이 전체의 15%를 넘으면 숫자를 그대로 믿기 어렵다. 카메라 한 대가
   * 죽으면 그 구역 10면이 통째로 보류가 되므로, 80면짜리 주차장에서 12면은
   * 카메라 한 대 반에 해당한다.
   */
  const trustworthy = computed(() => {
    if (!summary.value) return false
    const total = summary.value.total || 1
    return summary.value.uncertain / total <= 0.15
  })

  /** 층을 추천한다. 여유 있는 층 가운데 가장 위층을 고른다. */
  const recommendedFloor = computed(() => {
    const candidates = floors.value.filter((f) => f.free > 0 && f.level !== 'FULL')
    if (candidates.length === 0) return null
    return candidates.reduce((best, item) =>
      item.free > best.free ? item : best,
    )
  })

  // ---- 동작 ----
  async function fetchSummary() {
    loading.value = true
    try {
      summary.value = await occupancyApi.summary(lotId.value)
      updatedAt.value = Date.now()
      errorMessage.value = ''
      consecutiveErrors.value = 0
    } catch (error) {
      consecutiveErrors.value += 1
      // 한 번 실패했다고 화면을 비우지 않는다. 직전 숫자를 '몇 초 전'
      // 표기와 함께 그대로 두는 편이, 빈 화면보다 훨씬 쓸모 있다.
      errorMessage.value = error.message
    } finally {
      loading.value = false
    }
  }

  /**
   * 주기 갱신을 시작한다.
   *
   * setInterval 로 호출을 쌓지 않고 매번 다음 타이머를 거는 방식을 쓴다.
   * 서버가 느려졌을 때 interval 은 응답을 기다리지 않고 계속 쏘므로,
   * 느려질수록 요청이 쌓여 더 느려지는 악순환이 생긴다.
   */
  function startPolling() {
    stopPolling()
    const tick = async () => {
      await fetchSummary()
      // 연속 실패가 쌓이면 간격을 늘린다. 서버가 죽었는데 6초마다
      // 두드리면 복구를 방해한다.
      const backoff = Math.min(consecutiveErrors.value, 4)
      timer = setTimeout(tick, REFRESH_MS * (1 + backoff))
    }
    tick()
    clock = setInterval(() => {
      now.value = Date.now()
    }, 1000)
  }

  function stopPolling() {
    if (timer) clearTimeout(timer)
    if (clock) clearInterval(clock)
    timer = null
    clock = null
  }

  function setLot(value) {
    lotId.value = value
  }

  return {
    lotId,
    summary,
    loading,
    errorMessage,
    updatedAt,
    consecutiveErrors,
    floors,
    byType,
    totalFree,
    occupancyRate,
    ageMs,
    ageLabel,
    stale,
    trustworthy,
    recommendedFloor,
    fetchSummary,
    startPolling,
    stopPolling,
    setLot,
  }
})
