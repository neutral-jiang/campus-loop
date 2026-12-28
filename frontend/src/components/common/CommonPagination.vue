<template>
  <el-pagination
    v-model:current-page="innerPage"
    v-model:page-size="innerPageSize"
    :total="total"
    :page-sizes="[10, 20, 50, 100]"
    layout="total, sizes, prev, pager, next, jumper"
    background
    @size-change="emitChange"
    @current-change="emitChange"
  />
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{
  page: number
  pageSize: number
  total: number
}>()

const emit = defineEmits<{
  (e: 'change', payload: { page: number; pageSize: number }): void
}>()

const innerPage = computed({
  get: () => props.page,
  set: (v) => emitChange(v, props.pageSize),
})
const innerPageSize = computed({
  get: () => props.pageSize,
  set: (v) => emitChange(props.page, v),
})

function emitChange(page: number, pageSize: number) {
  emit('change', { page, pageSize })
}
</script>
