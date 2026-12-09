<script setup>
// 목록 화면이 모두 쓰는 표. 열 정의와 행 배열만 넘기면 된다.
defineProps({
  columns: { type: Array, required: true },
  rows: { type: Array, default: () => [] },
  rowKey: { type: String, default: 'id' },
  loading: { type: Boolean, default: false },
  emptyText: { type: String, default: '자료가 없습니다.' },
})

const emit = defineEmits(['row-click'])
</script>

<template>
  <table class="grid">
    <thead>
      <tr>
        <th v-for="col in columns" :key="col.key" :style="{ width: col.width }">
          {{ col.label }}
        </th>
      </tr>
    </thead>
    <tbody>
      <tr v-if="loading">
        <td :colspan="columns.length" class="center muted">불러오는 중…</td>
      </tr>
      <tr v-else-if="!rows.length">
        <td :colspan="columns.length" class="center muted">{{ emptyText }}</td>
      </tr>
      <tr
        v-else
        v-for="row in rows"
        :key="row[rowKey]"
        class="clickable"
        @click="emit('row-click', row)"
      >
        <td v-for="col in columns" :key="col.key">
          <!-- 열마다 다른 모양이 필요하면 이름 있는 슬롯으로 갈아 끼운다. -->
          <slot :name="`cell-${col.key}`" :row="row" :value="row[col.key]">
            {{ row[col.key] ?? '-' }}
          </slot>
        </td>
      </tr>
    </tbody>
  </table>
</template>
