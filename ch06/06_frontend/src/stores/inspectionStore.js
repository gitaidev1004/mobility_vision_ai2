import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

import { inspectionApi } from '@/api/inspectionApi'

/** 점검 항목 목록. 서버의 enum 과 순서까지 맞춘다. */
export const ITEMS = [
  { key: 'EXTERIOR_FRONT', label: '외관-전면', photo: true },
  { key: 'EXTERIOR_REAR', label: '외관-후면', photo: true },
  { key: 'EXTERIOR_LEFT', label: '외관-좌측', photo: true },
  { key: 'EXTERIOR_RIGHT', label: '외관-우측', photo: true },
  { key: 'GLASS', label: '유리·거울', photo: true },
  { key: 'TIRE', label: '타이어', photo: true },
  { key: 'INTERIOR', label: '실내 상태', photo: true },
  { key: 'ACCESSORY', label: '비품', photo: false },
]

export const CONDITIONS = [
  { key: 'OK', label: '정상' },
  { key: 'DIRTY', label: '오염' },
  { key: 'SCRATCH', label: '긁힘' },
  { key: 'DENT', label: '찌그러짐' },
  { key: 'BROKEN', label: '파손' },
  { key: 'MISSING', label: '분실' },
]

const DAMAGED = ['SCRATCH', 'DENT', 'BROKEN', 'MISSING']

export const useInspectionStore = defineStore('inspection', () => {
  const lines = ref(ITEMS.map((item) => ({
    item: item.key, condition: 'OK', note: '', photoCount: 0,
  })))
  const odometerKm = ref(0)
  const fuelPercent = ref(100)
  const pickup = ref(null)
  const diff = ref(null)
  const saving = ref(false)

  /** 손상으로 적었는데 사진이 없는 항목. 저장 버튼을 막는 근거가 된다. */
  const photoViolations = computed(() => lines.value.filter((line) => {
    const meta = ITEMS.find((i) => i.key === line.item)
    return meta?.photo && DAMAGED.includes(line.condition) && line.photoCount === 0
  }))

  const damagedCount = computed(() =>
    lines.value.filter((line) => DAMAGED.includes(line.condition)).length)

  /** 반납 주행거리가 인수보다 작으면 저장 전에 막는다. */
  const odometerError = computed(() => {
    if (!pickup.value) return ''
    return odometerKm.value < pickup.value.odometerKm
      ? `반납 주행거리가 인수 주행거리(${pickup.value.odometerKm.toLocaleString()}km)보다 작다`
      : ''
  })

  const canSave = computed(() =>
    photoViolations.value.length === 0 && !odometerError.value)

  async function loadPickup(contractNo) {
    const { data } = await inspectionApi.find(contractNo, 'PICKUP')
    pickup.value = data
    // 반납 점검은 인수 점검을 기본값으로 깔고 시작한다. 담당자가 바뀐 항목만
    // 고치면 되므로 입력 시간이 크게 줄고, 빠뜨리는 항목도 사라진다.
    lines.value = ITEMS.map((item) => {
      const found = data.lines.find((l) => l.item === item.key)
      return { item: item.key, condition: found?.condition ?? 'OK',
        note: '', photoCount: 0 }
    })
    odometerKm.value = data.odometerKm
    fuelPercent.value = data.fuelPercent
  }

  async function save(contractNo, type, inspector) {
    saving.value = true
    try {
      const payload = {
        odometerKm: odometerKm.value,
        fuelPercent: fuelPercent.value,
        inspector,
        lines: lines.value,
      }
      const { data } = type === 'PICKUP'
        ? await inspectionApi.registerPickup(contractNo, payload)
        : await inspectionApi.registerReturn(contractNo, payload)
      if (type === 'RETURN') {
        const result = await inspectionApi.diff(contractNo)
        diff.value = result.data
      }
      return data
    } finally {
      saving.value = false
    }
  }

  return { lines, odometerKm, fuelPercent, pickup, diff, saving,
    photoViolations, damagedCount, odometerError, canSave,
    loadPickup, save }
})
