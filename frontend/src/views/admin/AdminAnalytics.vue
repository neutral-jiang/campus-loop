<template>
  <div class="admin-page analytics-page">
    <div class="page-head">
      <div>
        <h2>运营统计看板</h2>
        <p class="page-subtitle">统计区间按 Asia/Shanghai 自然日计算，包含起止两天；默认最近 30 天。</p>
      </div>
      <el-button :loading="loading" @click="load">刷新</el-button>
    </div>

    <el-form :inline="true" class="filters" @submit.prevent>
      <el-form-item label="日期范围">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          :clearable="false"
          style="width: 280px"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loading" @click="load">查询</el-button>
        <el-button @click="resetRange">近 30 天</el-button>
      </el-form-item>
    </el-form>

    <StateBlock v-if="loading" type="loading" />
    <div v-else-if="error" class="error-block">
      <StateBlock type="error" description="运营统计加载失败，请检查网络或稍后重试" />
      <el-button type="primary" @click="load">重新加载</el-button>
    </div>

    <template v-else-if="data">
      <el-alert
        v-if="!data.metricsAvailable"
        class="notice"
        type="warning"
        :closable="false"
        show-icon
        title="订单/商品域指标暂不可用"
        description="当前仅展示会员收入与订单数；页面不会展示虚构的交易数据。"
      />

      <div class="metric-grid">
        <el-card shadow="never" class="metric-card">
          <div class="metric-label">完成订单数</div>
          <div class="metric-value">
            {{ data.completedOrderCount }}<span class="metric-unit">单</span>
          </div>
          <div class="metric-hint">仅统计区间内已完成订单</div>
        </el-card>
        <el-card shadow="never" class="metric-card">
          <div class="metric-label">完成成交额</div>
          <div class="metric-value">¥{{ data.completedTradeAmount }}</div>
          <div class="metric-hint">按下单时的商品挂牌价快照统计</div>
        </el-card>
        <el-card shadow="never" class="metric-card">
          <div class="metric-label">会费收入</div>
          <div class="metric-value">¥{{ data.membershipRevenue }}</div>
          <div class="metric-hint">区间内已支付会员订单 {{ data.membershipOrderCount }} 笔</div>
        </el-card>
        <el-card shadow="never" class="metric-card">
          <div class="metric-label">碳减排估算</div>
          <div class="metric-value">
            {{ data.carbonSavedKg }}<span class="metric-unit">kg</span>
          </div>
          <div class="metric-hint">课程模拟估算，非真实计量结论</div>
        </el-card>
      </div>

      <el-alert
        class="assumption"
        type="info"
        :closable="false"
        show-icon
        title="估算口径说明"
        :description="data.carbonAssumption"
      />

      <el-card shadow="never" class="panel">
        <template #header>
          <div class="panel-head">
            <span class="panel-title">热门类别排行（Top 5）</span>
            <span class="panel-hint">按完成订单数降序，并列按类别名称升序</span>
          </div>
        </template>
        <StateBlock
          v-if="data.hotCategories.length === 0"
          type="empty"
          description="所选日期范围内暂无已完成订单的类别数据"
        />
        <template v-else>
          <div ref="chartRef" class="chart" />
          <el-table :data="data.hotCategories" size="small" class="rank-table">
            <el-table-column label="排名" width="70">
              <template #default="{ $index }">{{ $index + 1 }}</template>
            </el-table-column>
            <el-table-column prop="categoryName" label="类别" min-width="140" />
            <el-table-column prop="orderCount" label="完成订单数（单）" width="150" />
            <el-table-column label="成交额（元）" width="150">
              <template #default="{ row }">¥{{ row.tradeAmount }}</template>
            </el-table-column>
          </el-table>
        </template>
      </el-card>

      <div class="footer-notes">
        <p>当前统计区间：{{ data.from }} 至 {{ data.to }}（Asia/Shanghai 自然日，含首尾两天）。</p>
        <p>按日交易趋势为 P1 增强，当前未接入；本页只展示接口返回的真实统计结果。</p>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { ElMessage } from 'element-plus'
import StateBlock from '@/components/common/StateBlock.vue'
import { getAnalyticsOverview, type AnalyticsOverview } from '@/api/analytics'

echarts.use([BarChart, GridComponent, TooltipComponent, CanvasRenderer])

type ChartInstance = ReturnType<typeof echarts.init>

const data = ref<AnalyticsOverview | null>(null)
const loading = ref(false)
const error = ref(false)
const dateRange = ref<string[]>(defaultRange())
const chartRef = ref<HTMLDivElement | null>(null)
let chart: ChartInstance | null = null

function formatDate(date: Date): string {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function defaultRange(): string[] {
  const today = new Date()
  const from = new Date(today.getFullYear(), today.getMonth(), today.getDate() - 29)
  return [formatDate(from), formatDate(today)]
}

function resetRange() {
  dateRange.value = defaultRange()
  load()
}

function disposeChart() {
  if (chart) {
    chart.dispose()
    chart = null
  }
}

function resizeChart() {
  chart?.resize()
}

function renderChart() {
  if (!chartRef.value || !data.value || data.value.hotCategories.length === 0) {
    disposeChart()
    return
  }
  if (!chart) {
    chart = echarts.init(chartRef.value)
  }
  const items = [...data.value.hotCategories].reverse()
  chart.setOption(
    {
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        formatter: (params: any) => {
          const index = Array.isArray(params) ? params[0]?.dataIndex : params?.dataIndex
          const item = items[index ?? 0]
          if (!item) return ''
          return `${item.categoryName || '未分类'}<br/>完成订单数：${item.orderCount} 笔<br/>成交额：¥${item.tradeAmount}`
        },
      },
      grid: { left: 16, right: 36, top: 16, bottom: 16, containLabel: true },
      xAxis: {
        type: 'value',
        minInterval: 1,
        name: '完成订单数',
        nameTextStyle: { color: '#909399' },
        axisLabel: { color: '#606266' },
        splitLine: { lineStyle: { type: 'dashed' } },
      },
      yAxis: {
        type: 'category',
        data: items.map((item) => item.categoryName || '未分类'),
        axisLabel: { color: '#606266', interval: 0 },
        axisTick: { show: false },
      },
      series: [
        {
          name: '完成订单数',
          type: 'bar',
          barMaxWidth: 28,
          data: items.map((item) => item.orderCount),
          label: { show: true, position: 'right', formatter: '{c} 笔' },
          itemStyle: { borderRadius: [0, 4, 4, 0] },
        },
      ],
    },
    true,
  )
  chart.resize()
}

async function load() {
  if (!dateRange.value || dateRange.value.length !== 2) {
    ElMessage.warning('请选择日期范围')
    return
  }
  loading.value = true
  error.value = false
  disposeChart()
  try {
    data.value = await getAnalyticsOverview({
      from: dateRange.value[0],
      to: dateRange.value[1],
    })
  } catch {
    data.value = null
    error.value = true
  }
  loading.value = false
  if (data.value) {
    await nextTick()
    renderChart()
  }
}

onMounted(() => {
  window.addEventListener('resize', resizeChart)
  load()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeChart)
  disposeChart()
})
</script>

<style scoped>
.analytics-page { max-width: 1200px; margin: 0 auto; }
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 8px; }
.page-head h2 { margin: 0; }
.page-subtitle { margin: 6px 0 0; color: #909399; font-size: 13px; }
.filters { margin-bottom: 8px; }
.error-block { padding: 24px 0; text-align: center; }
.notice { margin: 12px 0; }
.metric-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 16px; margin: 16px 0; }
.metric-card { border-radius: 8px; }
.metric-label { color: #606266; font-size: 14px; }
.metric-value { margin: 8px 0 6px; font-size: 28px; font-weight: 700; line-height: 1.35; }
.metric-unit { margin-left: 4px; color: #909399; font-size: 14px; font-weight: 400; }
.metric-hint { color: #909399; font-size: 12px; line-height: 1.6; }
.assumption { margin: 0 0 16px; }
.panel { margin-top: 16px; }
.panel-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.panel-title { font-weight: 600; }
.panel-hint { color: #909399; font-size: 12px; }
.chart { width: 100%; height: 320px; }
.rank-table { margin-top: 8px; }
.footer-notes { margin-top: 16px; color: #909399; font-size: 12px; line-height: 1.8; }
.footer-notes p { margin: 0; }
</style>
