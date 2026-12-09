import { defineStore } from 'pinia'
import { ref } from 'vue'
import { overstayApi } from '../api/charging'

/**
 * 장기 점유 후보와 확인 목록.
 *
 * 두 목록을 한 배열에 담지 않고 따로 둔 것이 핵심이다. 섞어 두면
 * 화면에서 필터로 가르게 되고, 언젠가 필터를 빼먹은 화면이 생긴다.
 * UNKNOWN 을 후보로 띄우면 통신 장애 한 번에 과태료 통보가 나간다.
 */
export const useOverstayStore = defineStore('overstay', () => {
  const candidates = ref([])
  const review = ref([])
  const history = ref([])
  const loading = ref(false)
  const error = ref(null)

  async function load(hours = 24) {
    loading.value = true
    try {
      const [cand, rev] = await Promise.all([
        overstayApi.candidates(hours),
        overstayApi.review(hours),
      ])
      candidates.value = cand
      review.value = rev
      error.value = null
    } catch (err) {
      error.value = err.message
    } finally {
      loading.value = false
    }
  }

  async function loadHistory(sessionId) {
    history.value = await overstayApi.history(sessionId)
  }

  /** 관리자 확정. 성공하면 목록을 다시 읽어 상태를 맞춘다. */
  async function confirm(sessionId, adminId) {
    await overstayApi.confirm(sessionId, adminId)
    await load()
  }

  return { candidates, review, history, loading, error, load, loadHistory, confirm }
})
