import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import authApi from '@/api/authApi'

const TOKEN_KEY = 'visit.accessToken'
const PROFILE_KEY = 'visit.profile'

/**
 * 로그인 사용자와 권한 상태.
 *
 * 토큰을 localStorage 에 둘지 메모리에만 둘지는 늘 고민거리다. 메모리에만
 * 두면 새로 고침할 때마다 다시 로그인해야 하고, localStorage 에 두면
 * 스크립트가 끼어들었을 때 토큰을 읽어 갈 수 있다. 이 교재는 입주민이
 * 휴대폰에서 자주 쓰는 화면이라는 점을 받아들여 localStorage 를 쓰되,
 * 토큰 유효 시간을 30분으로 짧게 잡아 위험을 줄였다.
 *
 * 역할 값도 함께 저장하지만, 그것은 메뉴를 그리기 위한 것일 뿐이다.
 * 사용자가 개발자 도구로 profile.role 을 'ADMIN' 으로 고치면 화면에
 * 관리자 메뉴가 뜨기는 한다. 그러나 그 메뉴를 눌러 보낸 요청은 서버가
 * 토큰을 보고 403 으로 돌려보낸다. 화면의 역할은 '보기 좋게 가리는 것'
 * 이지 '막는 것'이 아니다.
 */
export const useAuthStore = defineStore('auth', () => {
  // ---- 상태 ----
  const accessToken = ref('')
  const profile = ref(null)
  const loading = ref(false)
  const errorMessage = ref('')

  // ---- 파생 상태 ----
  const isLoggedIn = computed(() => Boolean(accessToken.value))
  const role = computed(() => profile.value?.role ?? '')
  const isResident = computed(() => role.value === 'RESIDENT')
  const isStaff = computed(() => role.value === 'STAFF' || role.value === 'ADMIN')
  const isAdmin = computed(() => role.value === 'ADMIN')
  const householdName = computed(() => profile.value?.householdName ?? '')

  /** 역할에 따라 상단 메뉴를 다르게 만든다. */
  const menus = computed(() => {
    if (!isLoggedIn.value) return []
    if (isStaff.value) {
      return [
        { name: 'admin-approval', label: '방문 승인' },
        { name: 'admin-alerts', label: '미등록 알림' },
        { name: 'visit-history', label: '방문 이력' },
      ]
    }
    return [
      { name: 'resident-home', label: '대시보드' },
      { name: 'vehicle-list', label: '내 차량' },
      { name: 'visit-request', label: '방문 예약' },
      { name: 'visit-list', label: '예약 목록' },
    ]
  })

  // ---- 동작 ----
  async function login(loginId, password) {
    loading.value = true
    errorMessage.value = ''
    try {
      const { data } = await authApi.login({ loginId, password })
      accessToken.value = data.accessToken
      profile.value = {
        userId: data.userId,
        loginId: data.loginId,
        userName: data.userName,
        role: data.role,
        roleLabel: data.roleLabel,
        householdId: data.householdId,
        householdName: data.householdName,
      }
      persist()
      return profile.value
    } catch (error) {
      errorMessage.value = error.message
      throw error
    } finally {
      loading.value = false
    }
  }

  function logout() {
    accessToken.value = ''
    profile.value = null
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(PROFILE_KEY)
  }

  /** 새로 고침 직후 저장된 로그인 정보를 되살린다. */
  function restore() {
    const token = localStorage.getItem(TOKEN_KEY)
    const saved = localStorage.getItem(PROFILE_KEY)
    if (!token || !saved) return
    try {
      accessToken.value = token
      profile.value = JSON.parse(saved)
    } catch (error) {
      // 저장된 값이 깨졌으면 지우고 로그인부터 다시 시킨다.
      logout()
    }
  }

  /** 토큰이 만료됐을 때 http 가 부른다. */
  function expire() {
    logout()
    errorMessage.value = '로그인이 만료되었습니다. 다시 로그인해 주세요.'
  }

  function persist() {
    localStorage.setItem(TOKEN_KEY, accessToken.value)
    localStorage.setItem(PROFILE_KEY, JSON.stringify(profile.value))
  }

  function hasRole(...roles) {
    return roles.includes(role.value)
  }

  return {
    accessToken,
    profile,
    loading,
    errorMessage,
    isLoggedIn,
    role,
    isResident,
    isStaff,
    isAdmin,
    householdName,
    menus,
    login,
    logout,
    restore,
    expire,
    hasRole,
  }
})
