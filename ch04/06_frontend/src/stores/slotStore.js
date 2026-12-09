import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import occupancyApi from '@/api/occupancyApi'

/**
 * 주차면 배치도 상태.
 *
 * 배치도는 다각형 좌표를 그대로 받아 SVG 로 그린다. 좌표를 서버에서 계산해
 * 보내는 이유는, 같은 좌표를 AI 서버·업무 서버·화면이 모두 봐야 하기
 * 때문이다. 화면이 제 나름대로 변환하면 "화면에서는 이 면인데 판정은 옆
 * 면"인 상황이 생기고, 그 어긋남은 눈으로 찾기가 거의 불가능하다.
 */
export const useSlotStore = defineStore('slot', () => {
  const slots = ref([])
  const zoneId = ref(null)
  const loading = ref(false)
  const errorMessage = ref('')
  const selectedCode = ref('')

  const counts = computed(() => {
    const result = { total: slots.value.length, FREE: 0, OCCUPIED: 0, UNCERTAIN: 0 }
    slots.value.forEach((slot) => {
      result[slot.state] = (result[slot.state] ?? 0) + 1
    })
    return result
  })

  const straddlingSlots = computed(() =>
    slots.value.filter((slot) => slot.straddling),
  )

  /** 점유인데 번호를 못 읽은 면. 운영자가 가장 먼저 보는 목록이다. */
  const occupiedWithoutPlate = computed(() =>
    slots.value.filter((slot) => slot.state === 'OCCUPIED' && !slot.plateNumber),
  )

  const selected = computed(() =>
    slots.value.find((slot) => slot.slotCode === selectedCode.value) ?? null,
  )

  /**
   * 배치도를 담을 SVG 의 보기 상자를 좌표에서 구한다.
   *
   * 카메라를 바꾸면 좌표 범위가 통째로 달라진다. 보기 상자를 고정값으로
   * 박아 두면 재보정 뒤 배치도가 화면 밖으로 나간다.
   */
  const viewBox = computed(() => {
    if (slots.value.length === 0) return '0 0 1280 720'
    let minX = Infinity
    let minY = Infinity
    let maxX = -Infinity
    let maxY = -Infinity
    slots.value.forEach((slot) => {
      slot.polygon.forEach(([x, y]) => {
        minX = Math.min(minX, x)
        minY = Math.min(minY, y)
        maxX = Math.max(maxX, x)
        maxY = Math.max(maxY, y)
      })
    })
    const pad = 24
    return `${minX - pad} ${minY - pad} ${maxX - minX + pad * 2} ${
      maxY - minY + pad * 2
    }`
  })

  async function fetchSlots(lotId, zone) {
    loading.value = true
    zoneId.value = zone
    try {
      slots.value = await occupancyApi.slots(lotId, zone)
      errorMessage.value = ''
    } catch (error) {
      errorMessage.value = error.message
    } finally {
      loading.value = false
    }
  }

  /** 다각형 좌표를 SVG points 속성 문자열로 바꾼다. */
  function toPoints(slot) {
    return slot.polygon.map(([x, y]) => `${x},${y}`).join(' ')
  }

  /** 면 번호를 그릴 중심 좌표. 다각형 무게중심을 쓴다. */
  function centroid(slot) {
    const points = slot.polygon
    let area = 0
    let cx = 0
    let cy = 0
    for (let i = 0; i < points.length; i += 1) {
      const [x1, y1] = points[i]
      const [x2, y2] = points[(i + 1) % points.length]
      const cross = x1 * y2 - x2 * y1
      area += cross
      cx += (x1 + x2) * cross
      cy += (y1 + y2) * cross
    }
    area /= 2
    if (area === 0) {
      return [points[0][0], points[0][1]]
    }
    return [cx / (6 * area), cy / (6 * area)]
  }

  function select(slotCode) {
    selectedCode.value = slotCode
  }

  return {
    slots,
    zoneId,
    loading,
    errorMessage,
    selectedCode,
    counts,
    straddlingSlots,
    occupiedWithoutPlate,
    selected,
    viewBox,
    fetchSlots,
    toPoints,
    centroid,
    select,
  }
})
