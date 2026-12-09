import { createRouter, createWebHistory } from 'vue-router'

// 화면 전환이 곧 업무 흐름이다. 경로를 계약 번호 중심으로 잡으면
// 담당자가 주소창만 보고도 지금 어느 계약을 다루는지 알 수 있다.
const routes = [
  { path: '/', redirect: '/dashboard' },
  { path: '/dashboard', name: 'dashboard',
    component: () => import('@/views/DashboardView.vue') },
  { path: '/vehicles', name: 'vehicles',
    component: () => import('@/views/VehicleListView.vue') },
  { path: '/vehicles/new', name: 'vehicle-new',
    component: () => import('@/views/VehicleFormView.vue') },
  { path: '/reservations', name: 'reservations',
    component: () => import('@/views/ReservationListView.vue') },
  { path: '/contracts/:contractNo', name: 'contract',
    component: () => import('@/views/ReservationDetailView.vue'), props: true },
  { path: '/contracts/:contractNo/pickup', name: 'pickup',
    component: () => import('@/views/PickupView.vue'), props: true },
  { path: '/contracts/:contractNo/pickup/inspection', name: 'pickup-inspection',
    component: () => import('@/views/InspectionPickupView.vue'), props: true },
  { path: '/contracts/:contractNo/return', name: 'return',
    component: () => import('@/views/ReturnView.vue'), props: true },
  { path: '/contracts/:contractNo/return/inspection', name: 'return-inspection',
    component: () => import('@/views/InspectionReturnView.vue'), props: true },
  { path: '/contracts/:contractNo/history', name: 'history',
    component: () => import('@/views/ContractHistoryView.vue'), props: true },
  { path: '/verifications', name: 'verifications',
    component: () => import('@/views/VerifyListView.vue') },
]

export default createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 }),
})
