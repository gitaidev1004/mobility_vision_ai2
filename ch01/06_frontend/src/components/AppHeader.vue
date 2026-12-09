<script setup>
// 상단 머리말과 메뉴. RouterLink 는 새로고침 없이 화면만 바꾼다.
const title = import.meta.env.VITE_APP_TITLE ?? '비전 AI 주차·차량 관리'

const menus = [
  { name: 'home', label: '대시보드' },
  { name: 'vehicle-list', label: '차량 목록' },
  { name: 'vehicle-new', label: '차량 등록' },
  { name: 'recognition', label: 'AI 번호판 인식' },
]
</script>

<template>
  <header class="app-header">
    <div class="layout header-inner">
      <h1>{{ title }}</h1>
      <nav>
        <RouterLink
          v-for="menu in menus"
          :key="menu.name"
          :to="{ name: menu.name }"
          class="menu"
        >
          {{ menu.label }}
        </RouterLink>
      </nav>
    </div>
  </header>
</template>

<style scoped>
.app-header {
  background: #1f2937;
  color: #fff;
}

.header-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

h1 {
  font-size: 17px;
  margin: 0;
}

nav {
  display: flex;
  gap: 4px;
}

.menu {
  color: #d1d5db;
  text-decoration: none;
  padding: 6px 10px;
  border-radius: 6px;
  font-size: 13px;
}

.menu:hover {
  background: rgba(255, 255, 255, 0.1);
}

/* 현재 열려 있는 메뉴는 vue-router 가 자동으로 이 클래스를 붙여 준다. */
.menu.router-link-active {
  background: #2563eb;
  color: #fff;
  font-weight: 700;
}
</style>
