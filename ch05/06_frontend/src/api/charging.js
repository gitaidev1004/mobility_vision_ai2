import client from './client'

/**
 * 충전 업무 API 모음.
 *
 * 화면이 axios 를 직접 부르지 않게 한 겹 감쌌다. 경로가 바뀌었을 때
 * 고칠 곳이 이 파일 하나로 줄어든다. 실제로 5.5 를 쓰는 동안 경로를
 * 두 번 바꿨는데, 화면 파일은 한 줄도 건드리지 않았다.
 */
export const stationApi = {
  list: () => client.get('/stations'),
  dashboard: (stationCode) => client.get(`/stations/${stationCode}/dashboard`),
  staleChargers: (minutes = 10) =>
    client.get('/stations/stale-chargers', { params: { minutes } }),
  sync: () => client.post('/stations/sync'),
}

export const reservationApi = {
  create: (payload) => client.post('/reservations', payload),
  byCharger: (chargerCode) => client.get('/reservations', { params: { chargerCode } }),
  confirm: (id) => client.post(`/reservations/${id}/confirm`),
  cancel: (id, reason) => client.delete(`/reservations/${id}`, { params: { reason } }),
  match: (chargerCode, plateNumber) =>
    client.get('/reservations/match', { params: { chargerCode, plateNumber } }),
}

export const sessionApi = {
  get: (id) => client.get(`/sessions/${id}`),
  history: (params) => client.get('/sessions', { params }),
  meters: (id) => client.get(`/sessions/${id}/meters`),
  close: (id, reason) => client.post(`/sessions/${id}/close`, null, { params: { reason } }),
  inferEnd: (id) => client.post(`/sessions/${id}/infer-end`),
}

export const overstayApi = {
  candidates: (hours = 24) => client.get('/overstay/candidates', { params: { hours } }),
  review: (hours = 24) => client.get('/overstay/review', { params: { hours } }),
  history: (sessionId) => client.get(`/overstay/sessions/${sessionId}/history`),
  confirm: (sessionId, adminId) =>
    client.post(`/overstay/sessions/${sessionId}/confirm`, { adminId }),
  stats: (days = 7) => client.get('/overstay/stats', { params: { days } }),
}

export const vehicleApi = {
  list: (q) => client.get('/ev-vehicles', { params: { q } }),
  register: (payload) => client.post('/ev-vehicles', payload),
}
