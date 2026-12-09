<script setup>
/**
 * 공통 목록 표 컴포넌트.
 *
 * 열 정의(columns)와 데이터(rows)만 넘기면 표를 그린다. 모든 프로젝트의
 * 목록 화면이 이 컴포넌트를 재사용하므로, 표 모양을 한 번만 다듬으면 된다.
 *
 * columns 예시:
 *   [{ key: 'plateNumber', label: '차량번호', width: '120px' }]
 */
defineProps({
  columns: { type: Array, required: true },
  rows: { type: Array, default: () => [] },
  rowKey: { type: String, default: 'id' },
  loading: { type: Boolean, default: false },
  emptyText: { type: String, default: '표시할 데이터가 없습니다.' },
})

defineEmits(['row-click'])
</script>

<template>
  <div class="table-wrap">
    <table>
      <thead>
        <tr>
          <th
            v-for="column in columns"
            :key="column.key"
            :style="column.width ? { width: column.width } : null"
          >
            {{ column.label }}
          </th>
        </tr>
      </thead>
      <tbody>
        <tr v-if="loading">
          <td :colspan="columns.length" class="muted center">불러오는 중입니다…</td>
        </tr>
        <tr v-else-if="rows.length === 0">
          <td :colspan="columns.length" class="muted center">{{ emptyText }}</td>
        </tr>
        <!--
          v-if 와 v-for 를 같은 요소에 함께 쓰면 안 된다(v-if 가 먼저 평가되어
          반복 변수를 쓸 수 없다). template 으로 한 겹 감싸서 분리한다.
        -->
        <template v-else>
          <tr
            v-for="row in rows"
            :key="row[rowKey]"
            class="clickable"
            @click="$emit('row-click', row)"
          >
            <td v-for="column in columns" :key="column.key">
              <!-- 열마다 다른 모양이 필요하면 부모가 슬롯으로 덮어쓸 수 있다. -->
              <slot :name="`cell-${column.key}`" :row="row" :value="row[column.key]">
                {{ row[column.key] ?? '-' }}
              </slot>
            </td>
          </tr>
        </template>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.table-wrap {
  overflow-x: auto;
}

.center {
  text-align: center;
}

.clickable:hover {
  background: #f8fafc;
  cursor: pointer;
}
</style>
