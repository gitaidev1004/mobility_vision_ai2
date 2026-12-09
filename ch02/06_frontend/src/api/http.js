import axios from 'axios'

/**
 * 공통 HTTP 클라이언트. 1장에서 만든 것을 그대로 쓴다.
 *
 * 2장에서 한 가지를 더했다. 업무 예외의 코드(code)를 Error 객체에 실어
 * 보낸다. 화면이 메시지 문자열을 비교해 분기하는 코드를 쓰지 않게 하기
 * 위해서다. '이미 입차 처리된 차량입니다' 같은 문구는 언제든 바뀐다.
 */
const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api/v1',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
})

http.interceptors.request.use(
  (config) => config,
  (error) => Promise.reject(error),
)

http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && 'success' in body) {
      if (!body.success) {
        const error = new Error(body.message ?? '요청에 실패했습니다.')
        error.code = body.code
        return Promise.reject(error)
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
    const wrapped = new Error(message)
    wrapped.code = body?.code ?? 'NETWORK_ERROR'
    wrapped.status = error.response?.status
    return Promise.reject(wrapped)
  },
)

export default http
