<script setup>
import { onMounted, ref } from 'vue'

import StatusPill from '@/components/StatusPill.vue'
import { useSettlementStore } from '@/stores/settlementStore'

/**
 * 미정산 내역과 수동 정산 화면.
 *
 * 번호를 손으로 고친 건에 표시를 달아 둔다. 그 건들이 분쟁으로 이어질
 * 확률이 높으므로, 담당자가 먼저 확인하도록 눈에 띄게 한다.
 */
const store = useSettlementStore()

const selected = ref(null)
const method = ref('CARD')
const memo = ref('')
const message = ref('')
const errorMessage = ref('')

const METHODS = [
  { value: 'CARD', label: '카드' },
  { value: 'CASH', label: '현금' },
  { value: 'MOBILE', label: '모바일' },
  { value: 'MANUAL', label: '수기 처리' },
]

function select(item) {
  selected.value = item
  memo.value = ''
  message.value = ''
  errorMessage.value = ''
}

async function settle() {
  if (!selected.value) return
  try {
    // 금액은 화면이 정하지 않고 목록에 실려 온 청구 금액을 그대로 보낸다.
    // 서버가 다시 한 번 맞춰 보므로, 그 사이 금액이 바뀌었다면 거절된다.
    await store.settle(
      selected.value.sessionId,
      selected.value.finalAmount,
      method.value,
      memo.value,
    )
    message.value = `${selected.value.plateNumber} 정산을 완료했습니다.`
    selected.value = null
  } catch (error) {
    errorMessage.value = error.message
  }
}

function at(value) {
  if (!value) return '—'
  return new Date(value).toLocaleString('ko-KR', {
    hour12: false,
    timeZone: 'Asia/Seoul',
  })
}

onMounted(() => store.fetchUnpaid())
</script>

<template>
  <div class="wrap">
    <h1 class="title">미정산 내역</h1>
    <p class="subtitle">
      출차했지만 수납이 끝나지 않은 건이다. 총 {{ store.items.length }}건 ·
      {{ store.totalAmount.toLocaleString() }}원 · 번호 수정 건
      {{ store.correctedCount }}건
    </p>

    <p v-if="errorMessage" class="alert err">{{ errorMessage }}</p>
    <p v-if="message" class="alert ok">{{ message }}</p>

    <div class="card">
      <div class="head">미정산 목록</div>
      <div class="body">
        <table class="grid">
          <tr>
            <th>차량번호</th>
            <th>입차</th>
            <th>출차</th>
            <th class="num">주차</th>
            <th class="num">청구액</th>
            <th>비고</th>
            <th></th>
          </tr>
          <tr
            v-for="item in store.items"
            :key="item.sessionId"
            :class="{ on: selected?.sessionId === item.sessionId }"
          >
            <td class="mono plate">{{ item.plateNumber }}</td>
            <td>{{ at(item.entryAt) }}</td>
            <td>{{ at(item.exitAt) }}</td>
            <td class="num">{{ item.parkedMinutes }}분</td>
            <td class="num">{{ item.finalAmount.toLocaleString() }}원</td>
            <td>
              <StatusPill :value="item.paymentStatus" />
              <span v-if="item.plateCorrected" class="pill warn">번호 수정</span>
            </td>
            <td>
              <button class="btn sec" @click="select(item)">정산</button>
            </td>
          </tr>
          <tr v-if="store.items.length === 0 && !store.loading">
            <td colspan="7" class="empty">미정산 건이 없습니다.</td>
          </tr>
        </table>
      </div>
    </div>

    <div v-if="selected" class="card">
      <div class="head">
        수동 정산 — <span class="mono">{{ selected.plateNumber }}</span>
      </div>
      <div class="body">
        <p v-if="selected.memo" class="note">{{ selected.memo }}</p>
        <div class="fields">
          <div>
            <label class="lab">청구 금액</label>
            <div class="amount">{{ selected.finalAmount.toLocaleString() }}원</div>
          </div>
          <div>
            <label class="lab">결제 수단</label>
            <select v-model="method" class="field">
              <option v-for="m in METHODS" :key="m.value" :value="m.value">
                {{ m.label }}
              </option>
            </select>
          </div>
          <div class="grow">
            <label class="lab">메모</label>
            <input v-model="memo" class="field wide" placeholder="처리 사유" />
          </div>
          <button class="btn" @click="settle">정산 완료</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.plate { font-weight: 700; }
.pill { margin-left: 4px; }
tr.on { background: #eff6ff; }
.empty { text-align: center; color: #9ca3af; padding: 20px; }
.fields { display: flex; gap: 12px; align-items: flex-end; }
.grow { flex: 1; }
.wide { width: 100%; }
.amount { font-size: 22px; font-weight: 700; }
.note { background: #fef3c7; color: #92400e; border-radius: 5px; padding: 8px 10px; font-size: 13px; margin-bottom: 10px; }
</style>
