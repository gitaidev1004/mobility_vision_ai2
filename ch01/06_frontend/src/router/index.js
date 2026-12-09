import { createRouter, createWebHistory } from 'vue-router'

import HomeView from '@/views/HomeView.vue'

/**
 * 화면 경로 정의.
 *
 * 목록·등록·인식 화면을 경로로 분리하면, 주소만으로 특정 화면을 바로 열 수
 * 있다. 상세 화면처럼 자주 열지 않는 화면은 동적 import 로 지연 로딩하여
 * 첫 화면이 빨리 뜨게 한다.
 */
const routes = [
  {
    path: '/',
    name: 'home',
    component: HomeView,
    meta: { title: '대시보드' },
  },
  {
    path: '/vehicles',
    name: 'vehicle-list',
    component: () => import('@/views/VehicleListView.vue'),
    meta: { title: '차량 목록' },
  },
  {
    path: '/vehicles/new',
    name: 'vehicle-new',
    component: () => import('@/views/VehicleFormView.vue'),
    meta: { title: '차량 등록' },
  },
  {
    path: '/recognition',
    name: 'recognition',
    component: () => import('@/views/RecognitionView.vue'),
    meta: { title: 'AI 번호판 인식' },
  },
  {
    // 존재하지 않는 주소는 대시보드로 돌려보낸다.
    path: '/:pathMatch(.*)*',
    redirect: '/',
  },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
})

// 화면이 바뀔 때마다 브라우저 탭 제목을 함께 바꾼다.
router.afterEach((to) => {
  const appTitle = import.meta.env.VITE_APP_TITLE ?? '주차 관리'
  document.title = to.meta.title ? `${to.meta.title} | ${appTitle}` : appTitle
})

export default router
