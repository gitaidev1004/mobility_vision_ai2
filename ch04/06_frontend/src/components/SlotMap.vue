<script setup>
import { useSlotStore } from '@/stores/slotStore'

/**
 * 주차면 배치도(4.6 (4)).
 *
 * 면을 사각형이 아니라 다각형으로 그린다. 카메라가 비스듬히 내려다보므로
 * 실제 화면에서 면은 사다리꼴이고, 그 모양 그대로 그려야 운영자가 "이 면이
 * 저 자리"를 눈으로 맞출 수 있다. 격자로 단순화하면 보기는 좋지만, 판정이
 * 틀렸을 때 어느 면인지 찾는 데 쓸 수 없다.
 *
 * 색은 네 가지다. 공실·점유·보류·선침범. 선침범을 따로 둔 이유는 그 면이
 * '점유'로 세어지지 않으면서도 운영자의 조치가 필요한 유일한 상태이기
 * 때문이다.
 */
const store = useSlotStore()

const emit = defineEmits(['select'])

function classOf(slot) {
  if (slot.straddling) return 'slot-straddling'
  if (slot.state === 'OCCUPIED') return 'slot-occupied'
  if (slot.state === 'UNCERTAIN') return 'slot-uncertain'
  return 'slot-free'
}

function pick(slot) {
  store.select(slot.slotCode)
  emit('select', slot)
}
</script>

<template>
  <svg class="map" :viewBox="store.viewBox" preserveAspectRatio="xMidYMid meet">
    <g v-for="slot in store.slots" :key="slot.slotCode" @click="pick(slot)">
      <polygon
        :points="store.toPoints(slot)"
        :class="[classOf(slot), { picked: store.selectedCode === slot.slotCode }]"
      />
      <text
        :x="store.centroid(slot)[0]"
        :y="store.centroid(slot)[1]"
        text-anchor="middle"
      >
        {{ slot.slotCode.split('-').pop() }}
      </text>
      <!-- 번호판은 면 번호 아래 작게. 없으면 아예 그리지 않는다.
           빈칸을 남겨 두면 '읽는 중'처럼 보여 기다리게 만든다. -->
      <text
        v-if="slot.plateNumber"
        class="plate"
        :x="store.centroid(slot)[0]"
        :y="store.centroid(slot)[1] + 22"
        text-anchor="middle"
      >
        {{ slot.plateNumber }}
      </text>
    </g>
  </svg>
</template>

<style scoped>
.map { width: 100%; height: auto; background: #2c3138; border-radius: 6px; }
polygon { stroke: #fff; stroke-width: 1.5; opacity: 0.86; cursor: pointer; }
polygon.picked { stroke: #4c8dff; stroke-width: 4; opacity: 1; }
text { fill: #fff; font-size: 17px; font-weight: 700; pointer-events: none; }
text.plate { font-size: 13px; font-weight: 500; fill: #e6e8ec; }
</style>
