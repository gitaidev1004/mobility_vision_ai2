import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

import { verifyApi } from '@/api/handoverApi'

/**
 * 번호 확인 요청 저장소.
 *
 * 대기 건수는 대시보드 맨 위에 늘 떠 있어야 한다. 화면마다 따로 세면 숫자가
 * 어긋나므로 여기서 한 번만 센다. 10초마다 다시 읽되, 사용자가 처리 중일 때는
 * 멈춘다. 처리하는 동안 목록이 바뀌면 누르려던 항목이 사라진다.
 */
export const useVerifyStore = defineStore('verify', () => {
  const pending = ref([])
  const busy = ref(false)
  const lastLoadedAt = ref(null)
  let timer = null

  const count = computed(() => pending.value.length)
  const oldest = computed(() => pending.value[0] ?? null)

  async function loadPending() {
    if (busy.value) return
    const { data } = await verifyApi.pending()
    pending.value = data
    lastLoadedAt.value = new Date()
  }

  function startPolling(intervalMs = 10000) {
    stopPolling()
    timer = setInterval(loadPending, intervalMs)
  }

  function stopPolling() {
    if (timer) clearInterval(timer)
    timer = null
  }

  async function decide(id, approved, decision) {
    busy.value = true
    try {
      const { data } = approved
        ? await verifyApi.approve(id, decision)
        : await verifyApi.reject(id, decision)
      pending.value = pending.value.filter((item) => item.id !== id)
      return data
    } finally {
      busy.value = false
    }
  }

  return { pending, busy, lastLoadedAt, count, oldest,
    loadPending, startPolling, stopPolling, decide }
})
