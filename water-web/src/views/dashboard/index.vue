<template>
  <div class="dashboard">
    <!-- 第一行：指标卡 -->
    <el-row :gutter="16">
      <el-col :span="4" v-for="card in cards" :key="card.title">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon" :style="{ background: card.color + '1f', color: card.color }">
            <el-icon :size="22"><component :is="card.icon" /></el-icon>
          </div>
          <div class="stat-info">
            <div class="stat-title">{{ card.title }}</div>
            <div class="stat-value">{{ card.value }}</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 第二行：近7日趋势 + 账单状态分布 -->
    <el-row :gutter="16" style="margin-top: 16px">
      <el-col :span="12">
        <el-card shadow="hover">
          <template #header><span>近7日趋势</span></template>
          <div ref="trendRef" class="chart-box"></div>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="hover">
          <template #header><span>账单状态分布</span></template>
          <div ref="pieRef" class="chart-box"></div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 第三行：各公司用水量 TOP + 最近账单 -->
    <el-row :gutter="16" style="margin-top: 16px">
      <el-col :span="12">
        <el-card shadow="hover">
          <template #header><span>各公司用水量 TOP</span></template>
          <div ref="barRef" class="chart-box"></div>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="hover">
          <template #header><span>最近账单</span></template>
          <el-table :data="recentBills" stripe size="small" height="320">
            <el-table-column prop="customerName" label="客户名" show-overflow-tooltip />
            <el-table-column prop="billMonth" label="账期" width="90" />
            <el-table-column prop="totalAmount" label="金额(元)" width="100" />
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="billStatusType(row.status)">{{ billStatusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="generateTime" label="生成时间" show-overflow-tooltip />
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <!-- 第四行：产销差(NRW)横幅 -->
    <el-row :gutter="16" style="margin-top: 16px">
      <el-col :span="24">
        <el-card shadow="hover">
          <template #header><span>产销差分析（NRW）</span></template>
          <div class="nrw-banner">
            <div class="nrw-item">
              <div class="nrw-value">{{ nrw.supplyVolume ?? '--' }}</div>
              <div class="nrw-label">供水量（吨）</div>
            </div>
            <div class="nrw-item">
              <div class="nrw-value">{{ nrw.billedVolume ?? '--' }}</div>
              <div class="nrw-label">售水量（吨）</div>
            </div>
            <div class="nrw-item">
              <div class="nrw-value">{{ nrw.lossVolume ?? '--' }}</div>
              <div class="nrw-label">损失量（吨）</div>
            </div>
            <div class="nrw-item">
              <div class="nrw-value" :style="{ color: nrwColor }">{{ nrwRateText }}</div>
              <div class="nrw-label">产销差率</div>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import * as echarts from '@/utils/echarts'
import {
  getDashboardStats, getRecentBills, getTrend, getBillStatus, getCompanyUsage, getNrw
} from '@/api/dashboard'
import type { Bill } from '@/types'

interface TrendData { dates: string[]; usage: number[]; bills: number[] }
interface BillStatusItem { status: number; name: string; count: number; amount: number }
interface CompanyUsage { companyCode: string; usage: number }
interface NrwData { supplyVolume: number; billedVolume: number; lossVolume: number; nrwRate: number }

const trendRef = ref<HTMLDivElement>()
const pieRef = ref<HTMLDivElement>()
const barRef = ref<HTMLDivElement>()
let chartInstances: echarts.ECharts[] = []

const cards = ref([
  { title: '仪表设备', value: 0, color: '#409EFF', icon: 'Odometer' },
  { title: '本月账单', value: 0, color: '#67C23A', icon: 'Document' },
  { title: '应收总额', value: '¥0', color: '#E6A23C', icon: 'Money' },
  { title: '支付金额', value: '¥0', color: '#909399', icon: 'Coin' },
  { title: 'IC卡', value: 0, color: '#9A66E8', icon: 'CreditCard' },
  { title: '异常读数', value: 0, color: '#F56C6C', icon: 'Warning' }
])

const recentBills = ref<Bill[]>([])
const billStatusItems = ref<BillStatusItem[]>([])
const nrw = ref<Partial<NrwData>>({})

const nrwColor = computed(() => {
  const r = Number(nrw.value.nrwRate)
  if (isNaN(r)) return '#303133'
  if (r > 15) return '#F56C6C'
  if (r >= 5) return '#E6A23C'
  return '#67C23A'
})
const nrwRateText = computed(() => {
  const r = Number(nrw.value.nrwRate)
  return isNaN(r) ? '--' : r.toFixed(1) + '%'
})

function fmtMoney(v: unknown): string {
  const n = Number(v)
  return '¥' + (isNaN(n) ? 0 : n).toLocaleString('zh-CN', { maximumFractionDigits: 2 })
}

function billStatusText(s: number) {
  return s === 1 ? '已缴' : s === 2 ? '逾期' : s === 3 ? '作废' : '未缴'
}
function billStatusType(s: number) {
  return s === 1 ? 'success' : s === 2 ? 'danger' : s === 3 ? 'info' : 'warning'
}

async function loadStats() {
  try {
    const res = await getDashboardStats()
    if (res.code === 200) {
      const d = res.data || {}
      cards.value[0].value = d.meterCount ?? 0
      cards.value[1].value = (d.billCount ?? 0) + ' 笔'
      cards.value[2].value = fmtMoney(d.totalBillAmount)
      cards.value[3].value = fmtMoney(d.totalPaidAmount)
      cards.value[4].value = d.icCardCount ?? 0
      cards.value[5].value = d.anomalyCount ?? 0
    }
  } catch {
    // request.ts 拦截器已 ElMessage.error，避免二次 toast
  }
}

async function loadTrend() {
  try {
    const res = await getTrend()
    if (res.code === 200) {
      const d: TrendData = res.data || { dates: [], usage: [], bills: [] }
      const chart = trendRef.value ? echarts.init(trendRef.value) : null
      if (chart) {
        chart.setOption({
          tooltip: { trigger: 'axis' },
          legend: { data: ['抄表用量(吨)', '账单金额(元)'] },
          grid: { left: '3%', right: '4%', bottom: '3%', containLabel: true },
          xAxis: { type: 'category', boundaryGap: false, data: d.dates || [] },
          yAxis: { type: 'value' },
          series: [
            { name: '抄表用量(吨)', type: 'line', smooth: true, data: d.usage || [], showSymbol: false, areaStyle: { opacity: 0.15 } },
            { name: '账单金额(元)', type: 'line', smooth: true, data: d.bills || [], showSymbol: false, areaStyle: { opacity: 0.15 } }
          ]
        })
        chartInstances.push(chart)
      }
    }
  } catch {
    // request.ts 拦截器已 ElMessage.error，避免二次 toast
  }
}

async function loadBillStatus() {
  try {
    const res = await getBillStatus()
    if (res.code === 200) {
      const items: BillStatusItem[] = (res.data && res.data.items) || []
      billStatusItems.value = items
      const chart = pieRef.value ? echarts.init(pieRef.value) : null
      if (chart) {
        chart.setOption({
          tooltip: { trigger: 'item', formatter: '{b}: {c} 笔 ({d}%)' },
          legend: { orient: 'vertical', right: 10, top: 'center' },
          series: [
            {
              name: '账单状态',
              type: 'pie',
              radius: ['40%', '65%'],
              avoidLabelOverlap: true,
              itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
              label: { show: false },
              data: items.map((i) => ({ name: i.name, value: i.count }))
            }
          ]
        })
        chartInstances.push(chart)
      }
    }
  } catch {
    // request.ts 拦截器已 ElMessage.error，避免二次 toast
  }
}

async function loadCompanyUsage() {
  try {
    const res = await getCompanyUsage()
    if (res.code === 200) {
      const list: CompanyUsage[] = res.data || []
      const chart = barRef.value ? echarts.init(barRef.value) : null
      if (chart) {
        chart.setOption({
          tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
          grid: { left: '3%', right: '4%', bottom: '3%', containLabel: true },
          xAxis: { type: 'category', data: list.map((i) => i.companyCode), axisLabel: { rotate: 30 } },
          yAxis: { type: 'value' },
          dataZoom: [{ type: 'inside' }],
          series: [
            {
              name: '用水量(吨)',
              type: 'bar',
              barMaxWidth: 40,
              itemStyle: { color: '#409EFF', borderRadius: [4, 4, 0, 0] },
              data: list.map((i) => i.usage)
            }
          ]
        })
        chartInstances.push(chart)
      }
    }
  } catch {
    // request.ts 拦截器已 ElMessage.error，避免二次 toast
  }
}

async function loadRecentBills() {
  try {
    const res = await getRecentBills()
    if (res.code === 200) {
      recentBills.value = res.data || []
    }
  } catch {
    // request.ts 拦截器已 ElMessage.error，避免二次 toast
  }
}

async function loadNrw() {
  try {
    const res = await getNrw()
    if (res.code === 200) {
      nrw.value = res.data || {}
    }
  } catch {
    // request.ts 拦截器已 ElMessage.error，避免二次 toast
  }
}

function handleResize() {
  chartInstances.forEach((c) => c.resize())
}

onMounted(async () => {
  await Promise.all([loadStats(), loadTrend(), loadBillStatus(), loadCompanyUsage(), loadRecentBills(), loadNrw()])
  await nextTick()
  handleResize()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  chartInstances.forEach((c) => c.dispose())
  chartInstances = []
})
</script>

<style scoped>
.dashboard { padding: 16px; }
.stat-card :deep(.el-card__body) { display: flex; align-items: center; gap: 12px; padding: 14px 12px; }
.stat-icon { width: 44px; height: 44px; border-radius: 10px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.stat-info { min-width: 0; }
.stat-value { font-size: 18px; font-weight: 700; color: #303133; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.stat-title { font-size: 12px; color: #909399; margin-bottom: 2px; }
.chart-box { width: 100%; height: 320px; }
.nrw-banner { display: flex; justify-content: space-around; align-items: center; padding: 8px 0; }
.nrw-item { text-align: center; min-width: 120px; }
.nrw-value { font-size: 28px; font-weight: 700; color: #303133; }
.nrw-label { font-size: 13px; color: #909399; margin-top: 6px; }
</style>
