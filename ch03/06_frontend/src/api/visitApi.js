import http from './http'

/**
 * 방문 예약 API.
 *
 * 조회 조건에 householdId 를 보내지 않는다. 입주민이 보낸 세대 번호는
 * 서버가 어차피 자기 세대로 덮어쓰므로, 보내 봐야 오해만 생긴다.
 */
export default {
  search(params = {}) {
    return http.get('/visits', { params }).then((res) => res.data)
  },

  get(visitId) {
    return http.get(`/visits/${visitId}`).then((res) => res.data)
  },

  create(payload) {
    return http.post('/visits', payload)
  },

  reschedule(visitId, payload) {
    return http.patch(`/visits/${visitId}/schedule`, payload)
  },

  cancel(visitId) {
    return http.delete(`/visits/${visitId}`)
  },

  history(params = {}) {
    return http.get('/visit-history', { params }).then((res) => res.data)
  },

  auditOf(visitId) {
    return http.get(`/visit-history/${visitId}/audit`).then((res) => res.data)
  },
}
