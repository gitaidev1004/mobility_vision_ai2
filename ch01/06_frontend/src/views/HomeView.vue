<script setup>
import { onMounted } from 'vue'

import { useVehicleStore } from '@/stores/vehicleStore'

// 대시보드: 등록 차량 현황을 요약해 보여 준다.
const store = useVehicleStore()

onMounted(() => {
  store.fetchVehicles()
})
</script>

<template>
  <section class="card">
    <h2>등록 차량 현황</h2>
    <p v-if="store.errorMessage" class="message error">{{ store.errorMessage }}</p>

    <div class="grid">
      <div class="stat">
        <div class="label">전체 등록 대수</div>
        <div class="value">{{ store.total }}</div>
      </div>
      <div class="stat">
        <div class="label">사용 중</div>
        <div class="value">{{ store.registeredCount }}</div>
      </div>
      <div
        class="stat"
        v-for="(count, label) in store.usageSummary"
        :key="label"
      >
        <div class="label">{{ label }}</div>
        <div class="value">{{ count }}</div>
      </div>
    </div>
  </section>

  <section class="card">
    <h2>시작하기</h2>
    <ol>
      <li>AI 추론 서버를 8000 포트로 실행한다.</li>
      <li>업무 서버(Spring Boot)를 8080 포트로 실행한다.</li>
      <li>
        <RouterLink :to="{ name: 'vehicle-new' }">차량 등록</RouterLink> 화면에서
        차량번호를 등록한다.
      </li>
      <li>
        <RouterLink :to="{ name: 'recognition' }">AI 번호판 인식</RouterLink>
        화면에서 차량 사진을 올려 인식 결과를 확인한다.
      </li>
    </ol>
    <p class="muted">
      1장에서는 공통 기반만 만든다. 입·출차와 요금 정산은 2장에서 이어서 구현한다.
    </p>
  </section>
</template>
