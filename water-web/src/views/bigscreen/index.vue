<template>
  <div class="screen-viewport">
    <div class="board" :style="boardStyle">
      <!-- 顶部标题栏 -->
      <header class="bs-header">
        <div class="header-side left">
          <span class="date-text">{{ dateStr }}</span>
          <span class="clock-text">{{ clockStr }}</span>
        </div>
        <h1 class="bs-title">水务数据资源整合可视化大屏</h1>
        <div class="header-side right">
          <span class="alarm-pill" @click="goAlarm">
            <i class="alarm-dot" /> 未处理报警 {{ alarmTotal }}
          </span>
          <button class="exit-btn" @click="exit">返回控制台</button>
        </div>
      </header>

      <!-- KPI 指标行 -->
      <section class="bs-kpis">
        <div class="kpi-card" v-for="k in kpis" :key="k.label">
          <div class="kpi-value" :style="{ color: k.color }">{{ k.value }}</div>
          <div class="kpi-label">{{ k.label }}</div>
        </div>
      </section>

      <!-- 主体三栏 -->
      <section class="bs-grid">
        <!-- 左列 -->
        <div class="bs-col">
          <div class="panel grow-40">
            <div class="panel-title">产销差率 NRW</div>
            <div ref="gaugeRef" class="chart chart-gauge"></div>
            <div class="nrw-legend">
              <span>供水量 <b>{{ fmt(nrwData.supplyVolume) }}</b> 吨</span>
              <span>售水量 <b>{{ fmt(nrwData.billedVolume) }}</b> 吨</span>
              <span>漏损 <b class="c-red">{{ fmt(nrwData.lossVolume) }}</b> 吨</span>
            </div>
          </div>
          <div class="panel grow-60">
            <div class="panel-title">各公司供水量排行</div>
            <div ref="companyRef" class="chart chart-fill"></div>
          </div>
        </div>

        <!-- 中列 -->
        <div class="bs-col wide">
          <div class="panel grow-62">
            <div class="panel-title">近7日供水 / 账单趋势</div>
            <div ref="trendRef" class="chart chart-fill"></div>
          </div>
          <div class="panel grow-38">
            <div class="panel-title">最近账单流水</div>
            <div class="scroll-wrap">
              <div class="scroll-list" :class="{ paused: bills.length <= 5 }">
                <div class="scroll-row" v-for="(b, i) in doubledBills" :key="i">
                  <span class="col-no">{{ b.billNo }}</span>
                  <span class="col-name">{{ b.customerName }}</span>
                  <span class="col-amount">¥{{ fmt(b.totalAmount) }}</span>
                  <span class="col-status" :class="statusClass(b.status)">{{ billStatusText(b.status) }}</span>
                  <span class="col-time">{{ (b.generateTime || '').replace('T', ' ').slice(0, 16) }}</span>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- 右列 -->
        <div class="bs-col">
          <div class="panel grow-50">
            <div class="panel-title">账单状态分布</div>
            <div ref="donutRef" class="chart chart-fill"></div>
          </div>
          <div class="panel grow-50">
            <div class="panel-title">报警类型分布</div>
            <div ref="alarmRef" class="chart chart-fill"></div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from '@/utils/echarts'
import {
  getDashboardStats, getTrend, getBillStatus, getCompanyUsage, getNrw, getRecentBills
} from '@/api/dashboard'
import { alarmStats } from '@/api/alarm'
import { request } from '@/api/request'

const router = useRouter()

/* ---------- 1920×1080 设计稿 scale 自适应 ---------- */
const boardStyle = ref<Record<string, string>>({})
function fit() {
  const s = Math.min(window.innerWidth / 1920, window.innerHeight / 1080)
  boardStyle.value = {
    width: '1920px',
    height: '1080px',
    transform: `translate(-50%, -50%) scale(${s})`
  }
}

/* ---------- 时钟 ---------- */
const dateStr = ref('')
const clockStr = ref('')
let clockTimer: number | undefined
function tick() {
  const d = new Date()
  const week = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()]
  const pad = (n: number) => String(n).padStart(2, '0')
  dateStr.value = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${week}`
  clockStr.value = `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

/* ---------- 数据 ---------- */
const kpis = ref<Array<{ label: string; value: string; color: string }>>([])
const alarmTotal = ref(0)
const nrwData = ref<{ supplyVolume: number; billedVolume: number; lossVolume: number }>({
  supplyVolume: 0, billedVolume: 0, lossVolume: 0
})
const bills = ref<any[]>([])
const doubledBills = computed(() => (bills.value.length > 5 ? [...bills.value, ...bills.value] : bills.value))

const fmt = (v: unknown) => {
  const n = Number(v)
  return Number.isNaN(n) ? String(v ?? '-') : n.toLocaleString('zh-CN', { maximumFractionDigits: 2 })
}
const billStatusText = (s: number) => (s === 1 ? '已缴' : s === 2 ? '逾期' : s === 3 ? '作废' : '未缴')
const statusClass = (s: number) => (s === 1 ? 'st-ok' : s === 2 ? 'st-overdue' : s === 3 ? 'st-void' : 'st-open')

/* ---------- 图表 ---------- */
const PALETTE = ['#00d4ff', '#2ee6ca', '#1684fc', '#ffd166', '#ff6b6b', '#9a66e8']
const AXIS_TEXT = '#9fd8ff'
const SPLIT_LINE = 'rgba(0, 212, 255, 0.12)'
let gaugeChart: echarts.ECharts | null = null
let companyChart: echarts.ECharts | null = null
let trendChart: echarts.ECharts | null = null
let donutChart: echarts.ECharts | null = null
let alarmChart: echarts.ECharts | null = null

const gaugeRef = ref<HTMLDivElement>()
const companyRef = ref<HTMLDivElement>()
const trendRef = ref<HTMLDivElement>()
const donutRef = ref<HTMLDivElement>()
const alarmRef = ref<HTMLDivElement>()

function baseOption() {
  return {
    backgroundColor: 'transparent',
    textStyle: { color: AXIS_TEXT }
  }
}

function renderGauge(rate: number | null) {
  if (!gaugeChart) return
  const v = Number(rate ?? 0)
  gaugeChart.setOption({
    ...baseOption(),
    series: [{
      type: 'gauge',
      startAngle: 210, endAngle: -30,
      min: 0, max: 50,
      radius: '92%', center: ['50%', '58%'],
      progress: { show: true, width: 14, itemStyle: { color: '#00d4ff' } },
      axisLine: { lineStyle: { width: 14, color: [[1, 'rgba(0,212,255,0.15)']] } },
      axisTick: { show: false },
      splitLine: { length: 8, lineStyle: { color: 'rgba(0,212,255,0.35)' } },
      axisLabel: { color: AXIS_TEXT, distance: 18, fontSize: 11 },
      pointer: { itemStyle: { color: '#00d4ff' }, width: 4 },
      anchor: { show: true, size: 8, itemStyle: { color: '#00d4ff' } },
      detail: {
        valueAnimation: true, formatter: (v: unknown) => Number(v).toFixed(2) + '%', color: '#00d4ff', fontSize: 30, fontWeight: 700,
        offsetCenter: [0, '38%']
      },
      data: [{ value: Math.min(v, 50) }]
    }]
  })
}

function renderCompany(rows: Array<{ companyCode: string; usage: number }>) {
  if (!companyChart) return
  const sorted = [...rows].sort((a, b) => a.usage - b.usage)
  companyChart.setOption({
    ...baseOption(),
    grid: { left: 8, right: 30, top: 6, bottom: 4, containLabel: true },
    xAxis: { type: 'value', axisLabel: { color: AXIS_TEXT, fontSize: 11 }, splitLine: { lineStyle: { color: SPLIT_LINE } } },
    yAxis: {
      type: 'category',
      data: sorted.map(r => r.companyCode),
      axisLabel: { color: AXIS_TEXT, fontSize: 12 },
      axisLine: { lineStyle: { color: 'rgba(0,212,255,0.3)' } },
      axisTick: { show: false }
    },
    series: [{
      type: 'bar', data: sorted.map(r => r.usage), barWidth: 12,
      itemStyle: {
        borderRadius: [0, 6, 6, 0],
        color: new echarts.graphic.LinearGradient(0, 0, 1, 0, [
          { offset: 0, color: '#1684fc' }, { offset: 1, color: '#00d4ff' }
        ])
      },
      label: { show: true, position: 'right', color: '#2ee6ca', fontSize: 11 }
    }]
  })
}

function renderTrend(t: { dates: string[]; usage: number[]; bills: number[] }) {
  if (!trendChart) return
  trendChart.setOption({
    ...baseOption(),
    grid: { left: 10, right: 16, top: 36, bottom: 6, containLabel: true },
    legend: { data: ['供水量(吨)', '账单金额(元)'], textStyle: { color: AXIS_TEXT }, top: 2, right: 10 },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: t.dates, axisLabel: { color: AXIS_TEXT, fontSize: 11 }, axisLine: { lineStyle: { color: 'rgba(0,212,255,0.3)' } } },
    yAxis: { type: 'value', axisLabel: { color: AXIS_TEXT, fontSize: 11 }, splitLine: { lineStyle: { color: SPLIT_LINE } } },
    series: [
      {
        name: '供水量(吨)', type: 'line', smooth: true, data: t.usage,
        lineStyle: { width: 3, color: '#00d4ff' },
        areaStyle: { color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
          { offset: 0, color: 'rgba(0,212,255,0.35)' }, { offset: 1, color: 'rgba(0,212,255,0)' }
        ]) },
        itemStyle: { color: '#00d4ff' }
      },
      {
        name: '账单金额(元)', type: 'line', smooth: true, data: t.bills,
        lineStyle: { width: 3, color: '#2ee6ca' },
        areaStyle: { color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
          { offset: 0, color: 'rgba(46,230,202,0.30)' }, { offset: 1, color: 'rgba(46,230,202,0)' }
        ]) },
        itemStyle: { color: '#2ee6ca' }
      }
    ]
  })
}

function renderDonut(items: Array<{ name: string; count: number }>) {
  if (!donutChart) return
  donutChart.setOption({
    ...baseOption(),
    tooltip: { trigger: 'item' },
    series: [{
      type: 'pie', radius: ['52%', '74%'], center: ['50%', '52%'],
      label: { color: AXIS_TEXT, formatter: '{b}\n{c}' },
      itemStyle: { borderColor: '#0a1e3c', borderWidth: 2 },
      data: items.map((it, i) => ({ name: it.name, value: it.count, itemStyle: { color: PALETTE[i % PALETTE.length] } }))
    }]
  })
}

function renderAlarm(byType: Record<string, number>) {
  if (!alarmChart) return
  const nameMap: Record<string, string> = {
    METER_ANOMALY: '抄表异常', BILL_OVERDUE: '账单逾期',
    RECONCILE_DIFF: '对账差异', IC_LOW_BALANCE: 'IC卡低余额'
  }
  const data = Object.entries(byType).map(([k, v], i) => ({
    name: nameMap[k] || k, value: Number(v), itemStyle: { color: PALETTE[i % PALETTE.length] }
  }))
  alarmChart.setOption({
    ...baseOption(),
    tooltip: { trigger: 'item' },
    series: [{
      type: 'pie', radius: ['40%', '68%'], roseType: 'radius', center: ['50%', '52%'],
      label: { color: AXIS_TEXT, formatter: '{b} {c}' },
      itemStyle: { borderColor: '#0a1e3c', borderWidth: 2 },
      data
    }]
  })
}

/* ---------- 加载 ---------- */
async function loadAll() {
  const [statsRes, nrwRes, companyRes, trendRes, billStatusRes, billsRes, alarmRes] = await Promise.all([
    getDashboardStats(), getNrw(), getCompanyUsage(), getTrend(), getBillStatus(),
    getRecentBills().catch(() => null),
    alarmStats().catch(() => null)
  ])
  if (statsRes.code === 200 && statsRes.data) {
    const d = statsRes.data
    kpis.value = [
      { label: '仪表设备（台）', value: fmt(d.meterCount), color: '#00d4ff' },
      { label: '本月账单（笔）', value: fmt(d.billCount), color: '#2ee6ca' },
      { label: '应收总额（元）', value: fmt(d.totalBillAmount), color: '#ffd166' },
      { label: '实收金额（元）', value: fmt(d.totalPaidAmount), color: '#2ee6ca' },
      { label: 'IC卡（张）', value: fmt(d.icCardCount), color: '#00d4ff' },
      { label: '异常读数（条）', value: fmt(d.anomalyCount), color: '#ff6b6b' }
    ]
  }
  if (nrwRes.code === 200 && nrwRes.data) {
    nrwData.value = nrwRes.data
    renderGauge(nrwRes.data.nrwRate)
  }
  if (companyRes.code === 200 && companyRes.data) renderCompany(companyRes.data)
  if (trendRes.code === 200 && trendRes.data) renderTrend(trendRes.data)
  if (billStatusRes.code === 200 && billStatusRes.data) {
    renderDonut((billStatusRes.data as any).items || [])
  }
  if (billsRes && billsRes.code === 200) {
    // recent-bills 返回直接数组（List），兼容分页结构
    const d: any = billsRes.data
    const rows = Array.isArray(d) ? d : (d?.records || [])
    bills.value = rows.slice(0, 8)
  }
  if (alarmRes && alarmRes.code === 200 && alarmRes.data) {
    alarmTotal.value = Number(alarmRes.data.total || 0)
    renderAlarm(alarmRes.data.byType || {})
  }
}

let refreshTimer: number | undefined
function goAlarm() { router.push('/alarm') }
function exit() { router.push('/dashboard') }

onMounted(async () => {
  fit()
  window.addEventListener('resize', fit)
  tick()
  clockTimer = window.setInterval(tick, 1000)
  await nextTick()
  gaugeChart = gaugeRef.value ? echarts.init(gaugeRef.value) : null
  companyChart = companyRef.value ? echarts.init(companyRef.value) : null
  trendChart = trendRef.value ? echarts.init(trendRef.value) : null
  donutChart = donutRef.value ? echarts.init(donutRef.value) : null
  alarmChart = alarmRef.value ? echarts.init(alarmRef.value) : null
  await loadAll()
  refreshTimer = window.setInterval(loadAll, 60 * 1000)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', fit)
  if (clockTimer) window.clearInterval(clockTimer)
  if (refreshTimer) window.clearInterval(refreshTimer)
  ;[gaugeChart, companyChart, trendChart, donutChart, alarmChart].forEach(c => c?.dispose())
})
</script>

<style scoped>
.screen-viewport {
  position: fixed;
  inset: 0;
  background: #0a1e3c;
  overflow: hidden;
}
.board {
  position: absolute;
  left: 50%;
  top: 50%;
  transform-origin: center center;
  background:
    radial-gradient(ellipse at 50% 0%, rgba(0, 212, 255, 0.12) 0, transparent 55%),
    radial-gradient(ellipse at 50% 100%, rgba(22, 132, 252, 0.10) 0, transparent 50%),
    #0a1e3c;
  display: flex;
  flex-direction: column;
  padding: 0 20px 16px;
  color: #cfe9ff;
}

/* ---------- 顶栏 ---------- */
.bs-header {
  height: 84px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: linear-gradient(180deg, rgba(0, 212, 255, 0.12) 0%, transparent 100%);
  border-bottom: 1px solid rgba(0, 212, 255, 0.25);
  margin: 0 -20px;
  padding: 0 24px;
}
.bs-title {
  margin: 0;
  font-size: 32px;
  font-weight: 700;
  letter-spacing: 6px;
  color: #eaf7ff;
  text-shadow: 0 0 18px rgba(0, 212, 255, 0.75);
}
.header-side { display: flex; align-items: center; gap: 14px; font-size: 14px; color: #9fd8ff; min-width: 300px; }
.header-side.right { justify-content: flex-end; }
.clock-text { font-size: 20px; font-weight: 600; color: #00d4ff; font-variant-numeric: tabular-nums; }
.alarm-pill {
  display: inline-flex; align-items: center; gap: 6px;
  padding: 4px 12px; border-radius: 14px;
  background: rgba(255, 107, 107, 0.15);
  border: 1px solid rgba(255, 107, 107, 0.5);
  color: #ffb3b3; cursor: pointer;
}
.alarm-dot { width: 8px; height: 8px; border-radius: 50%; background: #ff6b6b; box-shadow: 0 0 8px #ff6b6b; animation: blink 1.6s infinite; }
@keyframes blink { 0%, 100% { opacity: 1; } 50% { opacity: 0.3; } }
.exit-btn {
  background: transparent;
  border: 1px solid rgba(0, 212, 255, 0.5);
  color: #00d4ff;
  border-radius: 4px;
  padding: 5px 14px;
  font-size: 13px;
  cursor: pointer;
}
.exit-btn:hover { background: rgba(0, 212, 255, 0.12); }

/* ---------- KPI ---------- */
.bs-kpis {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 14px;
  margin: 14px 0;
}
.kpi-card {
  height: 92px;
  border-radius: 8px;
  background: linear-gradient(180deg, rgba(0, 212, 255, 0.10) 0%, rgba(0, 212, 255, 0.03) 100%);
  border: 1px solid rgba(0, 212, 255, 0.22);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  position: relative;
  overflow: hidden;
}
.kpi-card::after {
  content: '';
  position: absolute;
  left: 0; bottom: 0;
  width: 100%; height: 2px;
  background: linear-gradient(90deg, transparent, rgba(0, 212, 255, 0.7), transparent);
}
.kpi-value { font-size: 30px; font-weight: 700; font-variant-numeric: tabular-nums; text-shadow: 0 0 12px currentColor; }
.kpi-label { font-size: 13px; color: #7fb6d9; }

/* ---------- 主体网格 ---------- */
.bs-grid {
  flex: 1;
  display: grid;
  grid-template-columns: 460px 1fr 460px;
  gap: 14px;
  min-height: 0;
}
.bs-col { display: flex; flex-direction: column; gap: 14px; min-height: 0; }
.grow-40 { flex: 4; min-height: 0; }
.grow-60 { flex: 6; min-height: 0; }
.grow-62 { flex: 62; min-height: 0; }
.grow-38 { flex: 38; min-height: 0; }
.grow-50 { flex: 1; min-height: 0; }

/* ---------- 面板（四角描边装饰，纯 background 实现） ---------- */
.panel {
  position: relative;
  border: 1px solid rgba(0, 212, 255, 0.20);
  border-radius: 4px;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  min-height: 0;
  background:
    linear-gradient(#00d4ff, #00d4ff) left 0 top 0 / 14px 2px,
    linear-gradient(#00d4ff, #00d4ff) left 0 top 0 / 2px 14px,
    linear-gradient(#00d4ff, #00d4ff) right 0 top 0 / 14px 2px,
    linear-gradient(#00d4ff, #00d4ff) right 0 top 0 / 2px 14px,
    linear-gradient(#00d4ff, #00d4ff) left 0 bottom 0 / 14px 2px,
    linear-gradient(#00d4ff, #00d4ff) left 0 bottom 0 / 2px 14px,
    linear-gradient(#00d4ff, #00d4ff) right 0 bottom 0 / 14px 2px,
    linear-gradient(#00d4ff, #00d4ff) right 0 bottom 0 / 2px 14px,
    linear-gradient(180deg, rgba(0, 212, 255, 0.06) 0%, rgba(10, 30, 60, 0.4) 100%);
  background-repeat: no-repeat;
}

.panel-title {
  font-size: 15px;
  font-weight: 600;
  color: #eaf7ff;
  letter-spacing: 2px;
  padding-left: 10px;
  border-left: 3px solid #00d4ff;
  line-height: 1.3;
  margin-bottom: 6px;
}
.chart { width: 100%; }
.chart-gauge { flex: 1; min-height: 0; }
.chart-fill { flex: 1; min-height: 0; }

/* ---------- NRW 图例 ---------- */
.nrw-legend {
  display: flex;
  justify-content: space-around;
  font-size: 13px;
  color: #7fb6d9;
  padding-bottom: 2px;
}
.nrw-legend b { color: #eaf7ff; font-size: 15px; }
.c-red { color: #ff6b6b !important; }

/* ---------- 账单滚动列表 ---------- */
.scroll-wrap { flex: 1; overflow: hidden; min-height: 0; }
.scroll-list { animation: scrollUp 16s linear infinite; }
.scroll-wrap:hover .scroll-list { animation-play-state: paused; }
@keyframes scrollUp {
  from { transform: translateY(0); }
  to { transform: translateY(-50%); }
}
.scroll-row {
  display: grid;
  grid-template-columns: 1.6fr 0.9fr 0.9fr 0.6fr 1.1fr;
  gap: 8px;
  padding: 7px 4px;
  font-size: 13px;
  border-bottom: 1px dashed rgba(0, 212, 255, 0.12);
  align-items: center;
}
.col-no { color: #cfe9ff; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.col-name { color: #9fd8ff; }
.col-amount { color: #ffd166; text-align: right; font-variant-numeric: tabular-nums; }
.col-status { text-align: center; }
.col-time { color: #7fb6d9; font-size: 12px; }
.st-open { color: #ffd166; }
.st-ok { color: #2ee6ca; }
.st-overdue { color: #ff6b6b; }
.st-void { color: #7fb6d9; }
</style>
