import http from './http'

const LOT_ID = Number(import.meta.env.VITE_DEFAULT_LOT_ID ?? 1)

/**
 * 주차 세션 API.
 *
 * 화면이 쓰는 함수 이름을 업무 용어로 짓는다. postEntry 보다 enter 가
 * 읽기 쉽고, 나중에 경로가 바뀌어도 화면 코드를 고칠 일이 없다.
 */
export default {
  lotId: LOT_ID,

  /** 입차 등록 */
  async enter(plateNumber, options = {}) {
    const { data } = await http.post('/parking/sessions/entry', {
      lotId: LOT_ID,
      plateNumber,
      entryAt: options.entryAt ?? null,
      recognitionLogId: options.recognitionLogId ?? null,
      cameraId: options.cameraId ?? 'CAM-IN-01',
    })
    return data
  },

  /** 출차 등록 */
  async exit(plateNumber, options = {}) {
    const { data } = await http.post('/parking/sessions/exit', {
      lotId: LOT_ID,
      plateNumber,
      exitAt: options.exitAt ?? null,
      discountCodes: options.discountCodes ?? [],
      recognitionLogId: options.recognitionLogId ?? null,
      cameraId: options.cameraId ?? 'CAM-OUT-01',
      allowMissingEntry: options.allowMissingEntry ?? false,
    })
    return data
  },

  /** 출차 전 예상 금액 */
  async preview(plateNumber, discountCodes = []) {
    const { data } = await http.get('/parking/sessions/preview', {
      params: { lotId: LOT_ID, plateNumber, discountCodes },
      // axios 는 배열을 discountCodes[]=A 로 보낸다. 스프링이 읽는 모양은
      // discountCodes=A&discountCodes=B 이므로 직렬화를 바꿔 준다.
      paramsSerializer: { indexes: null },
    })
    return data
  },

  /** 현재 주차 중인 차량 */
  async parked() {
    const { data } = await http.get('/parking/sessions/parked', {
      params: { lotId: LOT_ID },
    })
    return data
  },

  /** 최근 입·출차 이벤트 */
  async recent(limit = 20) {
    const { data } = await http.get('/parking/sessions/recent', {
      params: { lotId: LOT_ID, limit },
    })
    return data
  },

  /** 차량번호로 주차 이력 */
  async history(plateNumber, limit = 10) {
    const { data } = await http.get('/parking/sessions/history', {
      params: { plateNumber, limit },
    })
    return data
  },

  /** 주차 세션 상세 */
  async detail(sessionId) {
    const { data } = await http.get(`/parking/sessions/${sessionId}`)
    return data
  },

  /** 차량번호 수동 수정 */
  async correctPlate(sessionId, plateNumber, reason) {
    const { data } = await http.patch(`/parking/sessions/${sessionId}/plate`, {
      plateNumber,
      reason,
    })
    return data
  },

  /** 대시보드 요약 */
  async summary() {
    const { data } = await http.get('/parking/dashboard/summary', {
      params: { lotId: LOT_ID },
    })
    return data
  },
}
