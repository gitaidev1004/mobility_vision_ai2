import axios from 'axios'

import { useAuthStore } from '@/stores/authStore'
import router from '@/router'

/**
 * 공통 HTTP 클라이언트.
 *
 * 1장에서 만든 뼈대에 인증 처리를 더했다. 달라진 곳은 두 군데다.
 *
 * 요청 가로채기에서 토큰을 붙인다. 화면마다 헤더를 적게 하면 한 군데를
 * 빠뜨렸을 때 그 화면만 401 이 나고, 원인을 찾느라 한참 헤맨다.
 *
 * 응답 가로채기에서 401 과 403 을 나눠 다룬다. 401 은 '로그인이 풀렸다'
 * 이므로 저장소를 비우고 로그인 화면으로 보낸다. 403 은 '로그인은
 * 되어 있는데 자격이 모자라다'이므로 그 자리에 머물면서 메시지만
 * 보여 준다. 둘을 같이 다루면 남의 세대 예약을 눌러 본 입주민이
 * 로그아웃되어 버린다.
 */
const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api/v1',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
})

http.interceptors.request.use(
  (config) => {
    const auth = useAuthStore()
    if (auth.accessToken) {
      config.headers.Authorization = `Bearer ${auth.accessToken}`
    }
    return config
  },
  (error) => Promise.reject(error),
)

http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && 'success' in body) {
      if (!body.success) {
        return Promise.reject(toError(body.message, body.code))
      }
      return { data: body.data, message: body.message }
    }
    return { data: body, message: '' }
  },
  (error) => {
    const body = error.response?.data
    const status = error.response?.status
    const code = body?.code ?? ''

    if (status === 401) {
      const auth = useAuthStore()
      auth.expire()
      // 로그인 뒤 원래 보려던 화면으로 돌려보내기 위해 경로를 남긴다.
      router.push({
        name: 'login',
        query: { redirect: router.currentRoute.value.fullPath },
      })
      return Promise.reject(toError('로그인이 필요합니다.', code))
    }

    if (status === 403) {
      return Promise.reject(toError(
        body?.message ?? '이 자료를 볼 권한이 없습니다.', code))
    }

    const message =
      body?.message ??
      (error.code === 'ECONNABORTED'
        ? '서버 응답이 지연되고 있습니다. 잠시 후 다시 시도해 주세요.'
        : '서버에 연결할 수 없습니다.')
    return Promise.reject(toError(message, code))
  },
)

/** 오류 코드를 함께 들고 다니는 Error 를 만든다. */
function toError(message, code) {
  const error = new Error(message ?? '요청에 실패했습니다.')
  error.code = code ?? ''
  return error
}

export default http
