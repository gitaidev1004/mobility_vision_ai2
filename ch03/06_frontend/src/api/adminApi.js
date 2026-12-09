import http from './http'

/** 관리사무소 전용 API. 입주민 화면에서는 부르지 않는다. */
export default {
  pending() {
    return http.get('/visits/pending').then((res) => res.data)
  },

  approve(visitId) {
    return http.post(`/visits/${visitId}/approve`)
  },

  reject(visitId, reason) {
    return http.post(`/visits/${visitId}/reject`, { reason })
  },

  alerts() {
    return http.get('/alerts').then((res) => res.data)
  },

  resolveAlert(alertId, note) {
    return http.post(`/alerts/${alertId}/resolve`, { note })
  },

  confirmPlate(payload) {
    return http.post('/entries/manual', payload)
  },
}
