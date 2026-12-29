<template>
  <div class="state-page">
    <StateBlock :type="type" :description="description" />
    <el-button @click="router.push('/items')">返回商品广场</el-button>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import StateBlock from '@/components/common/StateBlock.vue'

withDefaults(
  defineProps<{
    type: '403' | '404'
    description?: string
  }>(),
  { description: '' },
)

const router = useRouter()
</script>

<style scoped>
.state-page { max-width: 640px; margin: 8vh auto; text-align: center; }
</style>
