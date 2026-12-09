import http from './http'

/**
 * 차량 API 모듈.
 *
 * 화면 컴포넌트가 axios 를 직접 부르지 않게 하면, 주소가 바뀌어도 이 파일만
 * 고치면 된다. 함수 이름이 곧 업무 용어가 되므로 읽기도 쉬워진다.
 */
export const vehicleApi = {
  /** 차량 목록 조회(키워드 검색 포함) */
  async search(keyword = '') {
    const { data } = await http.get('/vehicles', { params: { keyword } })
    return data ?? []
  },

  /** 차량 상세 조회 */
  async findOne(vehicleId) {
    const { data } = await http.get(`/vehicles/${vehicleId}`)
    return data
  },

  /** 차량번호로 조회 */
  async findByPlate(plateNumber) {
    const { data } = await http.get(`/vehicles/plate/${encodeURIComponent(plateNumber)}`)
    return data
  },

  /** 차량 등록 */
  async register(payload) {
    const { data, message } = await http.post('/vehicles', payload)
    return { data, message }
  },

  /** 차량 수정 */
  async update(vehicleId, payload) {
    const { data, message } = await http.put(`/vehicles/${vehicleId}`, payload)
    return { data, message }
  },

  /** 차량 등록 해제 */
  async unregister(vehicleId) {
    const { message } = await http.delete(`/vehicles/${vehicleId}`)
    return message
  },
}

export default vehicleApi
