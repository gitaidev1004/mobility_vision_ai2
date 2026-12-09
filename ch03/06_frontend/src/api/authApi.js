import http from './http'

/** 로그인과 내 정보 조회. */
export default {
  login(payload) {
    return http.post('/auth/login', payload)
  },

  me() {
    return http.get('/auth/me')
  },

  myHousehold() {
    return http.get('/households/me')
  },
}
