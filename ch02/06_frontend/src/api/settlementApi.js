import http from './http'

const LOT_ID = Number(import.meta.env.VITE_DEFAULT_LOT_ID ?? 1)

/** 미정산 조회와 수동 정산 API. */
export default {
  async unpaid() {
    const { data } = await http.get('/parking/settlements/unpaid', {
      params: { lotId: LOT_ID },
    })
    return data
  },

  async settle(payload) {
    const { data } = await http.post('/parking/settlements', payload)
    return data
  },
}
