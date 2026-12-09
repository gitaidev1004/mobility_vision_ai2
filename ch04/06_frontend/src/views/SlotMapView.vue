<script setup>
import { onMounted, ref, watch } from 'vue'

import SlotMap from '@/components/SlotMap.vue'
import { useParkingStore } from '@/stores/parkingStore'
import { useSlotStore } from '@/stores/slotStore'

const props = defineProps({ zoneId: { type: String, required: true } })

const parking = useParkingStore()
const slots = useSlotStore()
const picked = ref(null)

function load() {
  slots.fetchSlots(parking.lotId, Number(props.zoneId))
}

onMounted(load)
watch(() => props.zoneId, load)
</script>

<template>
  <section class="card">
    <h2>
      주차면 배치도
      <span class="badge gray">구역 {{ zoneId }}</span>
    </h2>
    <div class="body">
      <SlotMap @select="(slot) => (picked = slot)" />
      <div class="legend">
        <span><i class="box free"></i>공실 {{ slots.counts.FREE }}</span>
        <span><i class="box occ"></i>점유 {{ slots.counts.OCCUPIED }}</span>
        <span><i class="box unc"></i>확인 필요 {{ slots.counts.UNCERTAIN }}</span>
        <span><i class="box str"></i>선 침범 {{ slots.straddlingSlots.length }}</span>
      </div>
    </div>
  </section>

  <section class="card" v-if="picked">
    <h2>{{ picked.slotCode }}</h2>
    <div class="body">
      <table class="kv">
        <tr><th>종류</th><td>{{ picked.typeLabel }}</td></tr>
        <tr><th>상태</th><td>{{ picked.state }}</td></tr>
        <tr><th>IoA</th><td>{{ picked.lastIoa ?? '-' }}</td></tr>
        <tr>
          <th>차량번호</th>
          <td>
            <!-- 번호가 없다고 상태가 의심스러운 것은 아니다. 두 신호는
                 끝까지 분리돼 있으므로 그 사실을 화면에서도 분명히 한다. -->
            {{ picked.plateNumber ?? '번호 미확보 (점유 판정은 유효)' }}
          </td>
        </tr>
        <tr><th>선 침범</th><td>{{ picked.straddling ? '예' : '아니오' }}</td></tr>
      </table>
    </div>
  </section>

  <section class="card" v-if="slots.occupiedWithoutPlate.length">
    <h2>점유 면 중 번호 미확보 {{ slots.occupiedWithoutPlate.length }}건</h2>
    <div class="body">
      <p class="hint">
        차는 있는데 번호를 읽지 못한 면이다. 잔여 공간 안내에는 영향이 없지만,
        입출차 기록과의 대조가 불가능하므로 불일치의 후보가 된다.
      </p>
      <span v-for="slot in slots.occupiedWithoutPlate" :key="slot.slotCode" class="chip">
        {{ slot.slotCode }}
      </span>
    </div>
  </section>
</template>

<style scoped>
.legend { display: flex; gap: 16px; font-size: 12px; margin-top: 10px; color: #4b5563; }
.box { display: inline-block; width: 11px; height: 11px; border-radius: 2px; margin-right: 5px; }
.box.free { background: #3fa45b; }
.box.occ { background: #d8452f; }
.box.unc { background: #c9ced6; }
.box.str { background: #e8743b; }
.kv { width: 100%; border-collapse: collapse; font-size: 13px; }
.kv th { width: 120px; background: #f3f4f6; text-align: left; padding: 6px 8px; }
.kv td { border-bottom: 1px solid #eceef1; padding: 6px 8px; }
.hint { font-size: 12px; color: #6b7280; margin-bottom: 8px; }
.chip { display: inline-block; background: #fef3c7; color: #92400e; border-radius: 10px; padding: 3px 10px; font-size: 12px; margin: 0 6px 6px 0; }
</style>
