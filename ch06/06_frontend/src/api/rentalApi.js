import http from './http'

/**
 * 차량·고객·계약 API.
 *
 * 화면은 이 모듈만 부른다. 주소가 바뀌어도 화면 코드는 그대로다.
 */
export const vehicleApi = {
  list: (availableOnly = false) =>
    http.get('/rental/vehicles', { params: { availableOnly } }),
  detail: (plateNumber) => http.get(`/rental/vehicles/${plateNumber}`),
  register: (payload) => http.post('/rental/vehicles', payload),
  // 번호가 한 글자만 다른 보유 차량. 확인 요청 화면이 쓴다.
  neighbours: (plateNumber) =>
    http.get(`/rental/vehicles/${plateNumber}/neighbours`),
}

export const customerApi = {
  search: (keyword) => http.get('/rental/customers', { params: { keyword } }),
  register: (payload) => http.post('/rental/customers', payload),
}

export const contractApi = {
  list: (status = 'RESERVED') =>
    http.get('/rental/contracts', { params: { status } }),
  overdue: () => http.get('/rental/contracts/overdue'),
  detail: (contractNo) => http.get(`/rental/contracts/${contractNo}`),
  reserve: (payload) => http.post('/rental/contracts', payload),
  cancel: (contractNo, reason) =>
    http.post(`/rental/contracts/${contractNo}/cancel`, { reason }),
  close: (contractNo) => http.post(`/rental/contracts/${contractNo}/close`),
  confirmation: (contractNo) =>
    http.get(`/rental/contracts/${contractNo}/confirmation`),
}

export const dashboardApi = {
  summary: () => http.get('/rental/dashboard/summary'),
  todayPickups: () => http.get('/rental/dashboard/today-pickups'),
}
