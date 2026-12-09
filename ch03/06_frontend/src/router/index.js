import { createRouter, createWebHistory } from 'vue-router'

import LoginView from '@/views/LoginView.vue'
import { useAuthStore } from '@/stores/authStore'

/**
 * 화면 경로 정의.
 *
 * 각 경로의 meta 에 들어갈 수 있는 값은 둘이다.
 *   requiresAuth : 로그인이 필요한가
 *   roles        : 들어갈 수 있는 역할 목록(없으면 모든 역할)
 *
 * 이 정보를 경로마다 적어 두면 가드가 한 벌로 끝난다. 화면마다
 * onMounted 에서 역할을 확인하는 방식은 화면이 늘 때마다 빠뜨릴
 * 자리가 늘고, 이미 그려진 뒤에 되돌리므로 한순간 보여서도 안 되는
 * 내용이 번쩍 보인다.
 */
const routes = [
  {
    path: '/login',
    name: 'login',
    component: LoginView,
    meta: { title: '로그인', requiresAuth: false },
  },
  {
    path: '/',
    name: 'resident-home',
    component: () => import('@/views/ResidentHomeView.vue'),
    meta: { title: '대시보드', requiresAuth: true, roles: ['RESIDENT'] },
  },
  {
    path: '/vehicles',
    name: 'vehicle-list',
    component: () => import('@/views/VehicleListView.vue'),
    meta: { title: '내 차량', requiresAuth: true, roles: ['RESIDENT'] },
  },
  {
    path: '/visits/new',
    name: 'visit-request',
    component: () => import('@/views/VisitRequestView.vue'),
    meta: { title: '방문 예약 신청', requiresAuth: true, roles: ['RESIDENT'] },
  },
  {
    path: '/visits',
    name: 'visit-list',
    component: () => import('@/views/VisitListView.vue'),
    meta: { title: '예약 목록', requiresAuth: true },
  },
  {
    path: '/visits/:visitId',
    name: 'visit-detail',
    component: () => import('@/views/VisitDetailView.vue'),
    props: true,
    meta: { title: '예약 상세', requiresAuth: true },
  },
  {
    path: '/admin/approvals',
    name: 'admin-approval',
    component: () => import('@/views/AdminApprovalView.vue'),
    meta: { title: '방문 승인', requiresAuth: true, roles: ['STAFF', 'ADMIN'] },
  },
  {
    path: '/admin/alerts',
    name: 'admin-alerts',
    component: () => import('@/views/AdminAlertView.vue'),
    meta: { title: '미등록 차량 알림', requiresAuth: true, roles: ['STAFF', 'ADMIN'] },
  },
  {
    path: '/history',
    name: 'visit-history',
    component: () => import('@/views/VisitHistoryView.vue'),
    meta: { title: '방문 이력', requiresAuth: true },
  },
  {
    path: '/forbidden',
    name: 'forbidden',
    component: () => import('@/views/ForbiddenView.vue'),
    meta: { title: '접근 불가', requiresAuth: false },
  },
  { path: '/:pathMatch(.*)*', redirect: '/' },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
})

/**
 * 경로 가드.
 *
 * 세 가지를 차례로 본다. 로그인 여부, 역할, 그리고 '관리사무소 계정이
 * 입주민 화면에 들어왔을 때'다. 세 번째를 빠뜨리면 경비 계정으로
 * 로그인한 사람이 입주민 대시보드를 열고, 그 화면이 /vehicles/me 를
 * 부르다가 세대가 없다는 오류를 본다. 막는 것이 아니라 제자리로
 * 보내 주는 편이 낫다.
 */
router.beforeEach((to) => {
  const auth = useAuthStore()

  if (to.meta.requiresAuth === false) {
    return true
  }
  if (!auth.isLoggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.meta.roles && !to.meta.roles.includes(auth.role)) {
    // 관리사무소 계정이 입주민 첫 화면으로 왔으면 승인 화면으로 보낸다.
    if (auth.isStaff && to.name === 'resident-home') {
      return { name: 'admin-approval' }
    }
    return { name: 'forbidden' }
  }
  return true
})

router.afterEach((to) => {
  const appTitle = import.meta.env.VITE_APP_TITLE ?? '방문 차량 관리'
  document.title = to.meta.title ? `${to.meta.title} | ${appTitle}` : appTitle
})

export default router
