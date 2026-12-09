<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'

import StatusPill from './StatusPill.vue'

/**
 * 입·출차 이벤트 목록.
 *
 * 입차와 출차를 한 표에 섞어 보여 준다. 운영자는 "지금 무슨 일이 일어나고
 * 있는가"를 시간순으로 보고 싶어 하지, 입차 목록과 출차 목록을 따로 보고
 * 싶어 하지 않는다.
 */
const props = defineProps({
  events: { type: Array, default: () => [] },
  dense: { type: Boolean, default: false },
})

const router = useRouter()

/** 시각을 Asia/Seoul 기준 HH:MM:SS 로 보여 준다. */
function clock(value) {
  if (!value) return '—'
  return new Date(value).toLocaleTimeString('ko-KR', {
    hour12: false,
    timeZone: 'Asia/Seoul',
  })
}

function money(value) {
  return value > 0 ? `${value.toLocaleString()}원` : '—'
}

/** 출차 시각이 있으면 출차 이벤트, 없으면 입차 이벤트로 본다. */
const rows = computed(() =>
  props.events.map((item) => ({
    ...item,
    kind: item.exitAt ? '출차' : '입차',
    at: item.exitAt ?? item.entryAt,
  })),
)

function openDetail(sessionId) {
  router.push({ name: 'session-detail', params: { sessionId } })
}
</script>

<template>
  <table class="grid">
    <thead>
      <tr>
        <th>시각</th>
        <th>차량번호</th>
        <th>구분</th>
        <th class="num">주차 시간</th>
        <th class="num">청구액</th>
        <th>상태</th>
        <th v-if="!dense">비고</th>
      </tr>
    </thead>
    <tbody>
      <tr
        v-for="row in rows"
        :key="row.sessionId"
        class="row"
        @click="openDetail(row.sessionId)"
      >
        <td class="mono">{{ clock(row.at) }}</td>
        <td class="mono plate">{{ row.plateNumber }}</td>
        <td>{{ row.kind }}</td>
        <td class="num">
          {{ row.parkedMinutes ?? row.elapsedMinutes ?? 0 }}분
        </td>
        <td class="num">{{ money(row.finalAmount) }}</td>
        <td>
          <StatusPill :value="row.status" />
          <StatusPill
            v-if="row.status === 'CLOSED'"
            :value="row.paymentStatus"
          />
        </td>
        <td v-if="!dense">
          <span v-if="row.plateCorrected" class="pill warn">번호 수정</span>
          <span v-if="row.seasonPass" class="pill info">정기권</span>
        </td>
      </tr>
      <tr v-if="rows.length === 0">
        <td :colspan="dense ? 6 : 7" class="empty">표시할 이벤트가 없습니다.</td>
      </tr>
    </tbody>
  </table>
</template>

<style scoped>
.row { cursor: pointer; }
.row:hover { background: #f8fafc; }
.plate { font-weight: 700; }
.empty { text-align: center; color: #9ca3af; padding: 20px; }
.pill { margin-right: 4px; }
</style>
