import { createRouter, createWebHistory } from 'vue-router'

import DashboardView from '@/views/DashboardView.vue'

/**
 * 화면은 두 묶음이다.
 *
 * - 운영자용: 대시보드, 배치도, 수요 분석, 불일치 점검
 * - 이용자용: 안내 페이지 하나
 *
 * 이용자 화면을 운영자 화면의 축소판으로 만들지 않았다. 이용자는 "어디로
 * 가야 하나" 하나만 알고 싶어 하고, 점유율이나 불일치 건수는 오히려
 * 판단을 방해한다.
 */
const routes = [
  { path: '/', name: 'dashboard', component: DashboardView },
  {
    path: '/floors/:floorNo',
    name: 'floor',
    component: () => import('@/views/FloorView.vue'),
    props: true,
  },
  {
    path: '/zones/:zoneId/map',
    name: 'slotMap',
    component: () => import('@/views/SlotMapView.vue'),
    props: true,
  },
  {
    path: '/demand',
    name: 'demand',
    component: () => import('@/views/DemandView.vue'),
  },
  {
    path: '/mismatch',
    name: 'mismatch',
    component: () => import('@/views/MismatchView.vue'),
  },
  {
    path: '/guide',
    name: 'guide',
    component: () => import('@/views/GuideView.vue'),
  },
]

export default createRouter({
  history: createWebHistory(),
  routes,
})
