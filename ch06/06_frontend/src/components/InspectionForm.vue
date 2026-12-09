<script setup>
import { useInspectionStore, ITEMS, CONDITIONS } from '@/stores/inspectionStore'
import PhotoSlots from './PhotoSlots.vue'

/**
 * 점검 입력 표.
 *
 * 인수와 반납이 같은 표를 쓴다. 표가 다르면 항목이 어긋나고, 어긋난 항목은
 * 비교할 수 없다. 반납 때는 인수 값이 미리 채워져 들어온다.
 */
defineProps({
  contractNo: { type: String, required: true },
  handoverType: { type: String, required: true },
})

const store = useInspectionStore()

function onUploaded(item) {
  const line = store.lines.find((l) => l.item === item)
  if (line) line.photoCount += 1
}

function labelOf(key) {
  return ITEMS.find((item) => item.key === key)?.label ?? key
}
</script>

<template>
  <div class="card">
    <div class="hd">계기판</div>
    <div class="bd">
      <label>주행거리(km)
        <input v-model.number="store.odometerKm" type="number" class="mono" />
      </label>
      <label>연료량(%)
        <input v-model.number="store.fuelPercent" type="number" min="0" max="100" />
      </label>
      <p v-if="store.odometerError" class="alert bad">{{ store.odometerError }}</p>
    </div>
  </div>

  <div class="card">
    <div class="hd">
      점검 항목
      <span v-if="store.damagedCount" class="pill warn">
        손상 {{ store.damagedCount }}건
      </span>
    </div>
    <div class="bd">
      <table class="grid">
        <tr><th>항목</th><th>상태</th><th>메모</th><th>사진</th></tr>
        <tr v-for="line in store.lines" :key="line.item">
          <td>{{ labelOf(line.item) }}</td>
          <td>
            <select v-model="line.condition">
              <option v-for="c in CONDITIONS" :key="c.key" :value="c.key">
                {{ c.label }}
              </option>
            </select>
          </td>
          <td><input v-model="line.note" placeholder="부위와 크기" /></td>
          <td>
            <PhotoSlots :contract-no="contractNo" :handover-type="handoverType"
                        :item="line.item" :count="line.photoCount"
                        @uploaded="onUploaded" />
          </td>
        </tr>
      </table>

      <p v-if="store.photoViolations.length" class="alert warn">
        손상으로 적은 항목 {{ store.photoViolations.length }}건에 사진이 없다.
        사진이 없으면 확인서를 만들 수 없으므로 저장할 수 없다.
      </p>
    </div>
  </div>
</template>

<style scoped>
label { margin-right: 14px; font-size: 13px; }
input, select { border: 1px solid var(--line); border-radius: 5px; padding: 6px 8px; }
</style>
