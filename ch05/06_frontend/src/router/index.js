import { createRouter, createWebHistory } from 'vue-router'

// 화면을 지연 적재한다. 대시보드만 먼저 내려받으면 첫 화면이 빨라진다.
// 관리자가 통계 화면을 여는 것은 하루에 몇 번뿐이다.
const routes = [
  { path: '/', redirect: '/dashboard' },
  {
    path: '/dashboard',
    name: 'dashboard',
    component: () => import('../views/DashboardView.vue'),
    meta: { title: '충전소 현황' },
  },
  {
    path: '/reservations',
    name: 'reservations',
    component: () => import('../views/ReservationView.vue'),
    meta: { title: '충전 예약' },
  },
  {
    path: '/sessions/:id',
    name: 'session-detail',
    component: () => import('../views/SessionDetailView.vue'),
    props: true,
    meta: { title: '충전 세션 상세' },
  },
  {
    path: '/overstay',
    name: 'overstay',
    component: () => import('../views/OverstayView.vue'),
    meta: { title: '장기 점유 후보' },
  },
  {
    path: '/notifications',
    name: 'notifications',
    component: () => import('../views/NotificationView.vue'),
    meta: { title: '관리자 알림' },
  },
  {
    path: '/stats',
    name: 'stats',
    component: () => import('../views/StatsView.vue'),
    meta: { title: '이용 통계' },
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 충전 구역 관리` : '충전 구역 관리'
})

export default router
