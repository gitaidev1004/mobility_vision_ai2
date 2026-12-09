import http from './http'

/** 입주민 차량 등록 API. */
export default {
  listMine() {
    return http.get('/vehicles/me').then((res) => res.data)
  },

  register(payload) {
    return http.post('/vehicles', payload)
  },

  changeInfo(vehicleId, payload) {
    return http.patch(`/vehicles/${vehicleId}`, payload)
  },

  remove(vehicleId) {
    return http.delete(`/vehicles/${vehicleId}`)
  },
}
