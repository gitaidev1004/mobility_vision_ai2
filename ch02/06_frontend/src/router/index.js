import { createRouter, createWebHistory } from 'vue-router'

import DashboardView from '@/views/DashboardView.vue'

/**
 * 화면 경로 정의.
 *
 * 대시보드만 바로 불러오고 나머지는 지연 로딩한다. 관리자가 하루 종일
 * 띄워 두는 화면은 대시보드 하나이고, 나머지는 필요할 때만 연다.
 */
const routes = [
  { path: '/', redirect: '/dashboard' },
  {
    path: '/dashboard',
    name: 'dashboard',
    component: DashboardView,
    meta: { title: '대시보드' },
  },
  {
    path: '/events',
    name: 'events',
    component: () => import('@/views/EventLogView.vue'),
    meta: { title: '입·출차 이벤트' },
  },
  {
    path: '/sessions/:sessionId',
    name: 'session-detail',
    component: () => import('@/views/SessionDetailView.vue'),
    props: true,
    meta: { title: '주차 상세' },
  },
  {
    path: '/fee-policy',
    name: 'fee-policy',
    component: () => import('@/views/FeePolicyView.vue'),
    meta: { title: '요금·할인 정책' },
  },
  {
    path: '/passes',
    name: 'passes',
    component: () => import('@/views/SeasonPassView.vue'),
    meta: { title: '정기권 관리' },
  },
  {
    path: '/unpaid',
    name: 'unpaid',
    component: () => import('@/views/UnpaidView.vue'),
    meta: { title: '미정산 정산' },
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
})

router.afterEach((to) => {
  const appTitle = import.meta.env.VITE_APP_TITLE ?? 'AI 스마트 주차장'
  document.title = to.meta.title ? `${to.meta.title} | ${appTitle}` : appTitle
})

export default router
