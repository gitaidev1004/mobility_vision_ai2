import axios from 'axios'

/**
 * 공통 axios 인스턴스.
 *
 * 타임아웃을 반드시 건다. 걸지 않으면 업무 서버가 충전기 응답을 기다리는
 * 동안 브라우저의 회전 아이콘도 함께 멈춘다. 관리자는 화면이 멈춘 것으로
 * 보고 새로고침을 반복하고, 그만큼 서버 부하가 늘어난다.
 */
const client = axios.create({
  baseURL: '/api/v1',
  timeout: 8000,
  headers: { 'Content-Type': 'application/json' },
})

// 응답 봉투(ApiResponse)를 여기서 한 번만 벗긴다. 화면마다 res.data.data
// 를 쓰면 한 군데만 빼먹어도 undefined 가 조용히 번진다.
client.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && 'success' in body) {
      if (!body.success) {
        return Promise.reject(new ApiError(body.code, body.message))
      }
      return body.data
    }
    return body
  },
  (error) => {
    if (error.code === 'ECONNABORTED') {
      return Promise.reject(new ApiError('TIMEOUT', '서버 응답이 없습니다.'))
    }
    const body = error.response?.data
    return Promise.reject(
      new ApiError(body?.code ?? 'NETWORK_ERROR', body?.message ?? '통신에 실패했습니다.')
    )
  }
)

export class ApiError extends Error {
  constructor(code, message) {
    super(message)
    this.name = 'ApiError'
    this.code = code
  }

  /** 사용자가 고칠 수 있는 오류인지. 그렇다면 안내 문구를 다르게 띄운다. */
  get recoverable() {
    return ['RESERVATION_OVERLAP', 'CHARGER_NOT_AVAILABLE', 'TIMEOUT'].includes(this.code)
  }
}

export default client
