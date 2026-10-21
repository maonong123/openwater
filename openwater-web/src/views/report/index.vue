<template>
  <div class="report-container">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>统计报表中心</span>
          <div class="actions">
            <template v-if="activeTab === 'monthly'">
              <el-select v-model="year" style="width: 120px" @change="loadAll">
                <el-option v-for="y in yearOptions" :key="y" :label="y + ' 年'" :value="y" />
              </el-select>
              <el-button v-perms="'report:report:monthly-export'" type="warning" :loading="exporting" @click="handleExport">导出 Excel</el-button>
            </template>
            <template v-else-if="activeTab === 'dma'">
              <el-date-picker v-model="dmaMonth" type="month" placeholder="选择月份" style="width: 140px" value-format="YYYY-MM" :clearable="false" @change="loadDma" />
            </template>
            <template v-else>
              <el-select v-model="year" style="width: 120px" @change="loadWorkorder">
                <el-option v-for="y in yearOptions" :key="y" :label="y + ' 年'" :value="y" />
              </el-select>
            </template>
          </div>
        </div>
      </template>

      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <!-- Tab 1: 月度报表（原有内容） -->
        <el-tab-pane label="月度报表" name="monthly">
      <!-- 年度 KPI -->
      <el-row :gutter="12" class="kpi-row">
        <el-col :span="6">
          <el-card shadow="never" class="kpi-card">
            <div class="kpi-value">{{ summary.totalSupply }}</div>
            <div class="kpi-label">年供水量（吨）</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never" class="kpi-card">
            <div class="kpi-value">{{ summary.totalSold }}</div>
            <div class="kpi-label">年售水量（吨）</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never" class="kpi-card nrw">
            <div class="kpi-value">{{ fmtPct(summary.nrw) }}</div>
            <div class="kpi-label">产销差率（NRW）</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="never" class="kpi-card recovery">
            <div class="kpi-value">{{ fmtPct(summary.recovery) }}</div>
            <div class="kpi-label">水费回收率</div>
          </el-card>
        </el-col>
      </el-row>

      <!-- 图表 -->
      <div ref="chartRef" class="chart" />

      <!-- 明细表 -->
      <el-table :data="rows" stripe border v-loading="loading" style="margin-top: 16px" max-height="420">
        <el-table-column prop="month" label="月份" width="90" fixed />
        <el-table-column prop="supply" label="供水量(吨)" align="right" />
        <el-table-column prop="sold" label="售水量(吨)" align="right" />
        <el-table-column label="产销差率" align="right" width="100">
          <template #default="{ row }">
            <span :class="(row.nrw ?? 0) > 20 ? 'nrw-bad' : ''">{{ fmtPct(row.nrw) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="供水量同比" align="right" width="110">
          <template #default="{ row }"><span :class="deltaClass(row.supplyYoY)">{{ fmtDelta(row.supplyYoY) }}</span></template>
        </el-table-column>
        <el-table-column label="供水量环比" align="right" width="110">
          <template #default="{ row }"><span :class="deltaClass(row.supplyMoM)">{{ fmtDelta(row.supplyMoM) }}</span></template>
        </el-table-column>
        <el-table-column prop="receivable" label="应收水费(元)" align="right" width="120" />
        <el-table-column prop="received" label="实收水费(元)" align="right" width="120" />
        <el-table-column label="水费回收率" align="right" width="100">
          <template #default="{ row }">{{ fmtPct(row.recovery) }}</template>
        </el-table-column>
        <el-table-column label="售水量同比" align="right" width="110">
          <template #default="{ row }"><span :class="deltaClass(row.soldYoY)">{{ fmtDelta(row.soldYoY) }}</span></template>
        </el-table-column>
      </el-table>
        </el-tab-pane>

        <!-- Tab 2: 分区水量平衡（简化 DMA） -->
        <el-tab-pane label="分区水量平衡" name="dma">
          <el-alert
            title="口径说明：简化 IWA 水量平衡——分区供水量 = 当期抄表用量合计；售水量 = 当期出账用量合计；漏损水量 = 供水量 - 售水量。售水大于供水（未抄表先出账）时漏损率按 0 展示。"
            type="info" :closable="false" style="margin-bottom: 14px"
          />
          <el-row :gutter="12" class="kpi-row">
            <el-col :span="6">
              <el-card shadow="never" class="kpi-card">
                <div class="kpi-value">{{ fmt2(dma.balance.supply) }}</div>
                <div class="kpi-label">分区供水量（吨）</div>
              </el-card>
            </el-col>
            <el-col :span="6">
              <el-card shadow="never" class="kpi-card">
                <div class="kpi-value">{{ fmt2(dma.balance.billed) }}</div>
                <div class="kpi-label">分区售水量（吨）</div>
              </el-card>
            </el-col>
            <el-col :span="6">
              <el-card shadow="never" class="kpi-card nrw">
                <div class="kpi-value">{{ fmt2(dma.balance.loss) }}</div>
                <div class="kpi-label">漏损水量（吨）</div>
              </el-card>
            </el-col>
            <el-col :span="6">
              <el-card shadow="never" class="kpi-card recovery">
                <div class="kpi-value">{{ fmtPct(dma.balance.lossRate) }}</div>
                <div class="kpi-label">综合漏损率</div>
              </el-card>
            </el-col>
          </el-row>

          <div ref="dmaChartRef" class="chart" />
          <div class="dma-note">各分区漏损率排行（漏损率越高的分区优先开展管网检漏）</div>

          <el-table :data="dma.items" stripe border v-loading="dmaLoading" style="margin-top: 10px" max-height="300">
            <el-table-column prop="companyName" label="分区（公司）" min-width="180" />
            <el-table-column prop="companyCode" label="编码" width="100" />
            <el-table-column label="供水量(吨)" align="right" width="120">
              <template #default="{ row }">{{ fmt2(row.supply) }}</template>
            </el-table-column>
            <el-table-column label="售水量(吨)" align="right" width="120">
              <template #default="{ row }">{{ fmt2(row.billed) }}</template>
            </el-table-column>
            <el-table-column label="漏损水量(吨)" align="right" width="130">
              <template #default="{ row }">{{ fmt2(row.loss) }}</template>
            </el-table-column>
            <el-table-column label="漏损率" align="right" width="110">
              <template #default="{ row }">
                <span :class="(row.lossRate ?? 0) >= 20 ? 'nrw-bad' : ''">{{ fmtPct(row.lossRate) }}</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- Tab 3: 工单统计 -->
        <el-tab-pane label="工单统计" name="workorder">
          <el-alert title="工单完成率 = 已完成工单数 ÷ 当月新增工单数；来源分布区分报警转工单、巡检转工单与手工创建。" type="info" :closable="false" style="margin-bottom: 14px" />
          <el-row :gutter="12" class="kpi-row">
            <el-col :span="6">
              <el-card shadow="never" class="kpi-card">
                <div class="kpi-value">{{ workorderReportData.summary.total }}</div>
                <div class="kpi-label">年度工单量</div>
              </el-card>
            </el-col>
            <el-col :span="6">
              <el-card shadow="never" class="kpi-card">
                <div class="kpi-value">{{ workorderReportData.summary.finished }}</div>
                <div class="kpi-label">已完成工单</div>
              </el-card>
            </el-col>
            <el-col :span="6">
              <el-card shadow="never" class="kpi-card recovery">
                <div class="kpi-value">{{ fmtPct(workorderReportData.summary.finishRate) }}</div>
                <div class="kpi-label">年度完成率</div>
              </el-card>
            </el-col>
            <el-col :span="6">
              <el-card shadow="never" class="kpi-card nrw">
                <div class="kpi-value">{{ workorderReportSourceTotal }}</div>
                <div class="kpi-label">联动工单</div>
              </el-card>
            </el-col>
          </el-row>

          <div ref="workorderChartRef" class="chart" />
          <el-row :gutter="12" style="margin-top: 8px">
            <el-col :span="12">
              <div class="distribution-title">工单类型分布</div>
              <div class="distribution-list">
                <!-- T5 契约修正：后端 byType/bySource 为 List<{name,count}>（ReportController L340~366 实码），
                     旧 Record 迭代形态按数组渲染出下标+[object Object]——改按 item.name/item.count 消费 -->
                <div v-for="item in workorderReportData.byType" :key="item.name" class="distribution-item">
                  <span>{{ item.name }}</span><strong>{{ item.count }}</strong>
                </div>
              </div>
            </el-col>
            <el-col :span="12">
              <div class="distribution-title">工单来源分布</div>
              <div class="distribution-list">
                <div v-for="item in workorderReportData.bySource" :key="item.name" class="distribution-item">
                  <span>{{ item.name }}</span><strong>{{ item.count }}</strong>
                </div>
              </div>
            </el-col>
          </el-row>
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, onBeforeUnmount, nextTick, watch } from 'vue'
import * as echarts from '@/utils/echarts'
import { ElMessage } from 'element-plus'
import { monthlyReport, exportMonthlyReport, dmaBalance, workorderReport, type MonthlyReport, type ReportRow, type DmaBalance, type WorkOrderReport } from '@/api/report'

const currentYear = new Date().getFullYear()
const year = ref(currentYear)
const yearOptions = computed(() => {
  const arr: number[] = []
  for (let y = currentYear; y >= currentYear - 5; y--) arr.push(y)
  return arr
})

const loading = ref(false)
const exporting = ref(false)
const rows = ref<ReportRow[]>([])
const summary = reactive<MonthlyReport['summary']>({
  totalSupply: 0, totalSold: 0, nrw: null, totalReceivable: 0, totalReceived: 0, recovery: null
})

const chartRef = ref<HTMLDivElement>()
let chart: echarts.ECharts | null = null

function fmtPct(v: number | null) {
  return v === null || v === undefined ? '-' : v + '%'
}
function fmtDelta(v: number | null) {
  if (v === null || v === undefined) return '-'
  return (v > 0 ? '+' : '') + v + '%'
}
function deltaClass(v: number | null) {
  if (v === null || v === undefined) return ''
  return v > 0 ? 'delta-up' : v < 0 ? 'delta-down' : ''
}

async function loadAll() {
  loading.value = true
  try {
    const res = await monthlyReport(year.value)
    if (res.code === 200 && res.data) {
      rows.value = res.data.rows || []
      Object.assign(summary, res.data.summary || {})
      await nextTick()
      renderChart()
    }
  } finally {
    loading.value = false
  }
}

function renderChart() {
  if (!chartRef.value) return
  if (!chart) {
    chart = echarts.init(chartRef.value)
    window.addEventListener('resize', onResize)
  }
  const months = rows.value.map(r => r.month.substring(5) + '月')
  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['供水量', '售水量', '产销差率'] },
    grid: { left: 60, right: 60, top: 40, bottom: 30 },
    xAxis: { type: 'category', data: months },
    yAxis: [
      { type: 'value', name: '吨' },
      { type: 'value', name: '%', axisLabel: { formatter: '{value}%' }, max: (v: number) => Math.max(50, Math.ceil(v)) }
    ],
    series: [
      { name: '供水量', type: 'bar', data: rows.value.map(r => r.supply), itemStyle: { color: '#409eff' } },
      { name: '售水量', type: 'bar', data: rows.value.map(r => r.sold), itemStyle: { color: '#67c23a' } },
      {
        name: '产销差率', type: 'line', yAxisIndex: 1, smooth: true,
        data: rows.value.map(r => r.nrw),
        itemStyle: { color: '#f56c6c' },
        lineStyle: { width: 3 }
      }
    ]
  })
}

function onResize() {
  chart?.resize()
}

/* ---------- 分区水量平衡（DMA Tab） ---------- */
const activeTab = ref('monthly')
const dmaMonth = ref(`${new Date().getFullYear()}-${String(new Date().getMonth() + 1).padStart(2, '0')}`)
const dmaLoading = ref(false)
const dma = ref<DmaBalance>({ month: '', items: [], balance: { supply: 0, billed: 0, loss: 0, lossRate: null } })
const dmaChartRef = ref<HTMLDivElement>()
let dmaChart: echarts.ECharts | null = null

const fmt2 = (v: number | null | undefined) => Number(v ?? 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

async function loadDma() {
  dmaLoading.value = true
  try {
    const [y, m] = dmaMonth.value.split('-').map(Number)
    const res = await dmaBalance({ year: y, month: m })
    if (res.code === 200 && res.data) {
      dma.value = res.data
      await nextTick()
      renderDmaChart()
    }
  } finally {
    dmaLoading.value = false
  }
}

function renderDmaChart() {
  if (!dmaChartRef.value) return
  if (!dmaChart) dmaChart = echarts.init(dmaChartRef.value)
  const items = [...dma.value.items].reverse() // 横向条形图：最高漏损率在顶部
  dmaChart.setOption({
    tooltip: { trigger: 'axis', valueFormatter: (v: unknown) => fmt2(Number(v)) + '%' },
    grid: { left: 10, right: 40, top: 10, bottom: 6, containLabel: true },
    xAxis: { type: 'value', axisLabel: { formatter: '{value}%' }, splitLine: { lineStyle: { color: '#f0f2f5' } } },
    yAxis: {
      type: 'category',
      data: items.map(i => i.companyName),
      axisLabel: { color: '#303133' },
      axisLine: { show: false }, axisTick: { show: false }
    },
    series: [{
      type: 'bar',
      data: items.map(i => i.lossRate ?? 0),
      barWidth: 18,
      itemStyle: {
        borderRadius: [0, 6, 6, 0],
        color: (p: { value: number }) => (p.value >= 20 ? '#f56c6c' : p.value >= 10 ? '#e6a23c' : '#67c23a')
      },
      label: { show: true, position: 'right', formatter: (p: { value: number }) => p.value + '%' }
    }]
  })
}

function onTabChange(name: string | number) {
  if (name === 'dma') loadDma()
  else if (name === 'workorder') loadWorkorder()
}

watch(dmaMonth, loadDma)

/* ---------- 工单统计 Tab ---------- */
const workorderReportData = ref<WorkOrderReport>({
  year: new Date().getFullYear(),
  rows: [],
  summary: { total: 0, finished: 0, finishRate: null },
  byType: [],
  bySource: []
})
const workorderChartRef = ref<HTMLDivElement>()
let workorderChart: echarts.ECharts | null = null
// T5 契约修正：bySource 为 List<{name,count}> 数组——按 name 归类求和（报警转/巡检转=联动工单口径）
const workorderReportSourceTotal = computed(() =>
  (workorderReportData.value.bySource || [])
    .filter(i => i.name === '报警转工单' || i.name === '巡检转工单')
    .reduce((sum, i) => sum + Number(i.count || 0), 0)
)

async function loadWorkorder() {
  const res = await workorderReport(year.value)
  if (res.code === 200 && res.data) {
    workorderReportData.value = res.data
    await nextTick()
    if (!workorderChart && workorderChartRef.value) workorderChart = echarts.init(workorderChartRef.value)
    if (workorderChart) {
      workorderChart.setOption({
        tooltip: { trigger: 'axis' },
        legend: { data: ['新增', '完成', '完成率(%)'], top: 0, right: 8 },
        grid: { left: 8, right: 44, top: 32, bottom: 6, containLabel: true },
        xAxis: { type: 'category', data: res.data.rows.map(r => r.month.slice(5) + '月'), axisLabel: { fontSize: 11 } },
        yAxis: [
          { type: 'value', minInterval: 1 },
          { type: 'value', axisLabel: { formatter: '{value}%' } }
        ],
        series: [
          { name: '新增', type: 'bar', data: res.data.rows.map(r => r.created), itemStyle: { color: '#1684fc' }, barWidth: 16 },
          { name: '完成', type: 'bar', data: res.data.rows.map(r => r.finished), itemStyle: { color: '#67c23a' } },
          { name: '完成率(%)', type: 'line', yAxisIndex: 1, smooth: true,
            data: res.data.rows.map(r => r.finishRate), itemStyle: { color: '#f56c6c' }, lineStyle: { width: 3 } }
        ]
      })
    }
  }
}

async function handleExport() {
  exporting.value = true
  try {
    await exportMonthlyReport(year.value)
    ElMessage.success('导出成功')
  } finally {
    exporting.value = false
  }
}

onMounted(loadAll)
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  chart?.dispose()
  chart = null
  dmaChart?.dispose()
  dmaChart = null
  workorderChart?.dispose()
  workorderChart = null
})
</script>

<style scoped>
.report-container { padding: 16px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.actions { display: flex; align-items: center; gap: 8px; }
.kpi-row { margin-bottom: 16px; }
.kpi-card { text-align: center; }
.kpi-value { font-size: 24px; font-weight: 700; color: #303133; }
.kpi-card.nrw .kpi-value { color: #f56c6c; }
.kpi-card.recovery .kpi-value { color: #67c23a; }
.kpi-label { font-size: 13px; color: #909399; margin-top: 4px; }
.chart { width: 100%; height: 300px; }
.dma-note { font-size: 12px; color: #909399; margin-top: 8px; text-align: center; }
.delta-up { color: #67c23a; }
.delta-down { color: #f56c6c; }
.nrw-bad { color: #f56c6c; font-weight: 600; }
.distribution-title { font-size: 13px; font-weight: 600; color: #606266; margin-bottom: 6px; }
.distribution-list { border: 1px solid #f0f2f5; border-radius: 6px; }
.distribution-item { display: flex; justify-content: space-between; padding: 8px 12px; font-size: 13px; border-bottom: 1px dashed #f0f2f5; }
.distribution-item:last-child { border-bottom: none; }
.distribution-item strong { color: #1684fc; }
</style>
