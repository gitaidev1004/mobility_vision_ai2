import axios from 'axios'

/**
 * 공통 HTTP 클라이언트.
 *
 * 모든 화면이 이 인스턴스를 통해 통신한다. 기본 주소, 타임아웃, 오류 처리를
 * 한곳에서 관리하므로 화면 코드에는 try-catch 가 거의 남지 않는다.
 */
const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api/v1',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
})

// 요청 가로채기: 공통 헤더를 붙이거나 로딩 표시를 켤 수 있다.
http.interceptors.request.use(
  (config) => {
    // 3장에서 로그인 기능을 붙이면 여기에 토큰을 추가한다.
    // config.headers.Authorization = `Bearer ${token}`
    return config
  },
  (error) => Promise.reject(error),
)

// 응답 가로채기: 공통 응답 봉투에서 data 만 꺼내고 오류 메시지를 다듬는다.
http.interceptors.response.use(
  (response) => {
    const body = response.data
    // 백엔드는 { success, data, code, message } 형태로 응답한다.
    if (body && typeof body === 'object' && 'success' in body) {
      if (!body.success) {
        return Promise.reject(new Error(body.message ?? '요청에 실패했습니다.'))
      }
      return { data: body.data, message: body.message }
    }
    return { data: body, message: '' }
  },
  (error) => {
    const body = error.response?.data
    const message =
      body?.message ??
      (error.code === 'ECONNABORTED'
        ? '서버 응답이 지연되고 있습니다. 잠시 후 다시 시도해 주세요.'
        : '서버에 연결할 수 없습니다.')
    return Promise.reject(new Error(message))
  },
)

export default http
