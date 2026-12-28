<template>
  <div class="state-block">
    <el-empty v-if="type === 'empty'" :description="description" />
    <el-result v-else-if="type === '403'" icon="warning" title="403" :sub-title="description" />
    <el-result v-else-if="type === '404'" icon="info" title="404" :sub-title="description" />
    <el-result v-else-if="type === 'error'" icon="error" title="加载失败" :sub-title="description" />
    <div v-else-if="type === 'loading'" class="state-loading">
      <el-skeleton :rows="3" animated />
    </div>
  </div>
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    type: 'empty' | '403' | '404' | 'error' | 'loading'
    description?: string
  }>(),
  { description: '' },
)
</script>

<style scoped>
.state-block { padding: 24px 0; }
.state-loading { max-width: 600px; margin: 0 auto; }
</style>
