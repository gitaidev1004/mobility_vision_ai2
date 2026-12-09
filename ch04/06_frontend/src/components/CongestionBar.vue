<script setup>
import { computed } from 'vue'

/**
 * 점유율 막대.
 *
 * 색을 점유율에 직접 매핑하지 않고 서버가 보낸 등급으로 칠한다. 화면이
 * 제 나름의 경계를 들고 있으면, 만차 기준을 92%에서 90%로 바꿀 때 서버와
 * 화면 두 곳을 고쳐야 하고 한쪽을 빠뜨리면 색과 글자가 어긋난다.
 */
const props = defineProps({
  rate: { type: Number, required: true },
  level: { type: String, required: true },
  uncertain: { type: Number, default: 0 },
  total: { type: Number, default: 0 },
})

const widthPct = computed(() => `${Math.round(props.rate * 100)}%`)
const uncertainPct = computed(() =>
  props.total > 0 ? `${Math.round((props.uncertain / props.total) * 100)}%` : '0%',
)
const color = computed(
  () =>
    ({
      SMOOTH: '#3fa45b',
      NORMAL: '#4c8dff',
      BUSY: '#f0b429',
      FULL: '#d8452f',
    })[props.level] ?? '#8b949e',
)
</script>

<template>
  <div class="bar">
    <i :style="{ width: widthPct, background: color }"></i>
    <!-- 보류 면은 점유와 따로 회색으로 겹쳐 둔다. 점유에 섞어 넣으면
         카메라가 죽었을 때 '만차'로 보이고, 빼 버리면 '여유'로 보인다.
         둘 다 사실이 아니다. -->
    <i class="uncertain" :style="{ width: uncertainPct }"></i>
  </div>
</template>

<style scoped>
.bar { background: #eef0f3; border-radius: 4px; height: 10px; display: flex; overflow: hidden; }
.bar > i { display: block; height: 10px; }
.uncertain { background: repeating-linear-gradient(45deg, #c9ced6, #c9ced6 3px, #e3e6ea 3px, #e3e6ea 6px); }
</style>
