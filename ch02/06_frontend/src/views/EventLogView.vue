<script setup>
import { onMounted, ref } from 'vue'

import EventTable from '@/components/EventTable.vue'
import PlateSearchBar from '@/components/PlateSearchBar.vue'
import RecognitionPanel from '@/components/RecognitionPanel.vue'
import parkingApi from '@/api/parkingApi'
import { useParkingStore } from '@/stores/parkingStore'

/**
 * 입·출차 이벤트 목록과 차량번호 검색.
 *
 * 검색어가 있으면 그 차량의 이력을, 없으면 최근 이벤트를 보여 준다.
 * 목록을 두 개 두지 않고 하나를 갈아 끼우는 이유는, 운영자가 검색 뒤에
 * "그래서 지금 상황은?"을 보려고 다시 돌아오기 때문이다.
 */
const store = useParkingStore()

const rows = ref([])
const keyword = ref('')
const loading = ref(false)
const message = ref('')

async function search(value) {
  keyword.value = value
  loading.value = true
  message.value = ''
  try {
    if (!value) {
      await store.refresh()
      rows.value = store.events
    } else {
      rows.value = await parkingApi.history(value, 20)
      if (rows.value.length === 0) {
        message.value = `${value} 의 주차 기록이 없습니다.`
      }
    }
  } catch (error) {
    message.value = error.message
    rows.value = []
  } finally {
    loading.value = false
  }
}

/** 인식 결과를 받으면 그 번호로 바로 이력을 조회한다. */
function onRecognized(result) {
  if (result?.plate_number) {
    search(result.plate_number)
  }
}

onMounted(() => search(''))
</script>

<template>
  <div class="wrap">
    <h1 class="title">입·출차 이벤트</h1>
    <p class="subtitle">
      차량번호로 검색하면 해당 차량의 주차 이력만 표시된다.
    </p>

    <div class="card">
      <div class="head">AI 번호판 인식</div>
      <div class="body">
        <RecognitionPanel event-type="ENTRY" @recognized="onRecognized" />
      </div>
    </div>

    <div class="card">
      <div class="head">
        {{ keyword ? `${keyword} 주차 이력` : '최근 입·출차 이벤트' }}
      </div>
      <div class="body">
        <PlateSearchBar :loading="loading" @search="search" />
        <p v-if="message" class="alert err">{{ message }}</p>
        <EventTable :events="rows" />
      </div>
    </div>
  </div>
</template>
