<script setup>
import { RouterLink, RouterView, useRoute } from 'vue-router'
import { computed } from 'vue'

const route = useRoute()

const menus = [
  { name: 'dashboard', label: '대시보드', to: '/dashboard' },
  { name: 'events', label: '입·출차', to: '/events' },
  { name: 'unpaid', label: '미정산', to: '/unpaid' },
  { name: 'fee-policy', label: '요금 정책', to: '/fee-policy' },
  { name: 'passes', label: '정기권', to: '/passes' },
]

// 상세 화면에서도 상위 메뉴가 선택된 것으로 보이게 한다.
const activeName = computed(() =>
  route.name === 'session-detail' ? 'events' : route.name,
)
</script>

<template>
  <div class="topnav">
    <div class="brand">AI 스마트 주차장</div>
    <nav class="menu">
      <RouterLink
        v-for="menu in menus"
        :key="menu.name"
        :to="menu.to"
        :class="{ on: activeName === menu.name }"
      >
        {{ menu.label }}
      </RouterLink>
    </nav>
  </div>
  <RouterView />
</template>

<style scoped>
.topnav { background: #1f2937; color: #fff; padding: 12px 20px; }
.brand { font-size: 16px; font-weight: 700; }
.menu { margin-top: 6px; }
.menu a { color: #b9c2cf; font-size: 13px; margin-right: 18px; text-decoration: none; padding-bottom: 3px; }
.menu a.on { color: #fff; border-bottom: 2px solid #4c8dff; }
</style>
