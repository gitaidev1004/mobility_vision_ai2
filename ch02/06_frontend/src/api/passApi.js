import http from './http'

const LOT_ID = Number(import.meta.env.VITE_DEFAULT_LOT_ID ?? 1)

/** 정기권 API. */
export default {
  async list() {
    const { data } = await http.get('/parking/passes', {
      params: { lotId: LOT_ID },
    })
    return data
  },

  async issue(payload) {
    const { data } = await http.post('/parking/passes', payload, {
      params: { lotId: LOT_ID },
    })
    return data
  },

  async extend(passId, endsOn) {
    const { data } = await http.patch(`/parking/passes/${passId}/extend`, null, {
      params: { endsOn },
    })
    return data
  },

  async cancel(passId, reason) {
    const { data } = await http.delete(`/parking/passes/${passId}`, {
      params: { reason },
    })
    return data
  },
}
