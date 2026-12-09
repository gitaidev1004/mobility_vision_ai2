<script setup>
import { computed } from 'vue'

/**
 * 시간대별 주차 수요 차트(4.6 (6)).
 *
 * 차트 라이브러리를 쓰지 않고 SVG 로 직접 그린다. 막대 24개와 선 하나뿐
 * 이라 라이브러리가 주는 이득보다 번들 크기가 더 크고, 주차장 입구 모니터는
 * 사양이 낮아 무거운 차트가 눈에 띄게 끊긴다.
 *
 * 막대는 입·출차 건수, 선은 재차 대수다. 둘을 겹쳐야 하는 이유가 있다.
 * 입차가 가장 많은 시각(8시)과 가장 붐비는 시각(11시)이 어긋나는데, 막대만
 * 보면 8시에 증설이 필요하다고 잘못 읽는다.
 */
const props = defineProps({
  rows: { type: Array, required: true },
})

const width = 720
const height = 220
const padding = { top: 12, right: 36, bottom: 24, left: 36 }

const maxCount = computed(() =>
  Math.max(1, ...props.rows.map((row) => Math.max(row.entry, row.exit))),
)
const maxParked = computed(() =>
  Math.max(1, ...props.rows.map((row) => row.parked)),
)

const innerW = width - padding.left - padding.right
const innerH = height - padding.top - padding.bottom
const barW = computed(() => innerW / (props.rows.length * 2.4))

function barX(index, offset = 0) {
  return padding.left + (innerW / props.rows.length) * index + offset * barW.value
}

function barY(value) {
  return padding.top + innerH - (value / maxCount.value) * innerH
}

function barH(value) {
  return (value / maxCount.value) * innerH
}

/** 재차 대수 꺾은선. 오른쪽 축 기준이다. */
const parkedPath = computed(() =>
  props.rows
    .map((row, index) => {
      const x = barX(index, 1)
      const y = padding.top + innerH - (row.parked / maxParked.value) * innerH
      return `${index === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`
    })
    .join(' '),
)

const peak = computed(() =>
  props.rows.reduce((best, row) => (row.parked > best.parked ? row : best), props.rows[0]),
)
</script>

<template>
  <div>
    <svg :viewBox="`0 0 ${width} ${height}`" class="chart">
      <line
        :x1="padding.left"
        :y1="padding.top + innerH"
        :x2="width - padding.right"
        :y2="padding.top + innerH"
        stroke="#dfe3e8"
      />
      <g v-for="(row, index) in rows" :key="row.hour">
        <rect
          class="entry"
          :x="barX(index, 0)"
          :y="barY(row.entry)"
          :width="barW"
          :height="barH(row.entry)"
        />
        <rect
          class="exit"
          :x="barX(index, 1.05)"
          :y="barY(row.exit)"
          :width="barW"
          :height="barH(row.exit)"
        />
        <text
          v-if="row.hour % 3 === 0"
          class="tick"
          :x="barX(index, 1)"
          :y="height - 8"
          text-anchor="middle"
        >
          {{ row.hour }}
        </text>
      </g>
      <path :d="parkedPath" class="parked" />
    </svg>
    <p class="legend">
      <span class="key entry"></span> 입차
      <span class="key exit"></span> 출차
      <span class="key parked"></span> 재차 대수
      <strong v-if="peak">— 최대 {{ peak.parked }}대 ({{ peak.hour }}시)</strong>
    </p>
  </div>
</template>

<style scoped>
.chart { width: 100%; height: auto; }
rect.entry { fill: #4c8dff; }
rect.exit { fill: #c9ced6; }
path.parked { fill: none; stroke: #e8743b; stroke-width: 2.5; }
text.tick { font-size: 10px; fill: #6b7280; }
.legend { font-size: 12px; color: #6b7280; margin-top: 6px; }
.key { display: inline-block; width: 10px; height: 10px; border-radius: 2px; margin: 0 4px 0 10px; vertical-align: middle; }
.key.entry { background: #4c8dff; }
.key.exit { background: #c9ced6; }
.key.parked { background: #e8743b; }
</style>
