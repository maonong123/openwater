<template>
  <div class="workorder-container">
    <!-- 统计卡 -->
    <el-row :gutter="12" class="stat-row">
      <el-col :span="6"><div class="stat-card danger"><div class="stat-value">{{ stats.pending }}</div><div class="stat-label">待派单</div></div></el-col>
      <el-col :span="6"><div class="stat-card warn"><div class="stat-value">{{ stats.processing }}</div><div class="stat-label">处理中</div></div></el-col>
      <el-col :span="6"><div class="stat-card ok"><div class="stat-value">{{ stats.finished }}</div><div class="stat-label">已完成</div></div></el-col>
      <el-col :span="6"><div class="stat-card"><div class="stat-value">{{ stats.todayNew }}</div><div class="stat-label">今日新增</div></div></el-col>
    </el-row>

    <!-- 时效分析 -->
    <div class="stat-row" style="display: flex; gap: 12px; margin-bottom: 16px;">
      <div class="time-card" style="flex: 1;"><div class="time-value">{{ timeliness.avgDispatchHours }}<span class="time-unit">h</span></div><div class="time-label">平均派单时长</div></div>
      <div class="time-card" style="flex: 1;"><div class="time-value">{{ timeliness.avgFinishHours }}<span class="time-unit">h</span></div><div class="time-label">平均完成时长</div></div>
      <div class="time-card" style="flex: 1;"><div class="time-value">{{ timeliness.within24Rate ?? '-' }}<span class="time-unit">%</span></div><div class="time-label">24h 内完成率</div></div>
      <div class="time-card" style="flex: 1;"><div class="time-value">{{ timeliness.over48Unfinished }}</div><div class="time-label">超48h未完成</div></div>
    </div>

    <!-- 时效趋势（近14天） -->
    <el-card style="margin-bottom: 16px">
      <template #header><span>工单时效趋势（近 14 天：新增 / 完成 / 平均完成时长）</span></template>
      <div ref="trendRef" class="trend-chart" />
    </el-card>

    <el-card>
      <template #header>
        <div class="card-header">
          <span>工单管理</span>
          <div>
            <el-button v-perms="'ops:workorder:export'" type="warning" :loading="exporting" @click="handleExport">导出 Excel</el-button>
            <el-button v-perms="'ops:workorder:create'" type="primary" :icon="Plus" @click="openCreate()">新建工单</el-button>
          </div>
        </div>
      </template>

      <el-form :model="query" inline class="filter-form" @submit.prevent="onSearch">
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="工单号 / 标题 / 处理人" clearable style="width: 190px" @keyup.enter="onSearch" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 110px" @change="onSearch">
            <el-option label="待派单" :value="0" />
            <el-option label="处理中" :value="1" />
            <el-option label="已完成" :value="2" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="query.orderType" placeholder="全部" clearable style="width: 120px" @change="onSearch">
            <el-option label="故障维修" :value="1" />
            <el-option label="现场复核" :value="2" />
            <el-option label="催缴协办" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="onSearch">查询</el-button>
        </el-form-item>
      </el-form>

      <el-table :data="list" stripe v-loading="loading" border>
        <el-table-column prop="orderNo" label="工单号" width="160" />
        <el-table-column label="类型" width="96" align="center">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ typeText(row.orderType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="标题" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="order-title">{{ row.title }}</span>
            <div class="order-desc">{{ row.description }}</div>
          </template>
        </el-table-column>
        <el-table-column label="优先级" width="76" align="center">
          <template #default="{ row }">
            <el-tag :type="levelType(row.priority)" size="small" effect="dark" round>{{ levelText(row.priority) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="86" align="center">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="处理人" width="90" align="center">
          <template #default="{ row }">{{ row.handler || '-' }}</template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">{{ (row.createTime || '').replace('T', ' ').slice(0, 19) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right" align="center">
          <template #default="{ row }">
            <el-button v-if="row.status === 0" v-perms="'ops:workorder:dispatch'" link type="primary" @click="openDispatch(row)">派单</el-button>
            <el-button v-if="row.status === 1" v-perms="'ops:workorder:finish'" link type="success" @click="openFinish(row)">完成</el-button>
            <span v-if="row.status === 2" class="result-text" :title="row.result">{{ row.result || '-' }}</span>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="query.current"
        v-model:page-size="query.size"
        :total="total"
        :page-sizes="[10, 20, 50, 100]"
        layout="total, sizes, prev, pager, next, jumper"
        @current-change="loadData"
        @size-change="loadData"
        style="margin-top: 16px"
      />
    </el-card>

    <!-- 新建工单 -->
    <el-dialog v-model="createVisible" title="新建工单" width="520px">
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="80px">
        <el-form-item label="类型">
          <el-select v-model="createForm.orderType" style="width: 100%">
            <el-option label="故障维修" :value="1" />
            <el-option label="现场复核" :value="2" />
            <el-option label="催缴协办" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="标题" prop="title">
          <el-input v-model="createForm.title" placeholder="工单标题" maxlength="60" />
        </el-form-item>
        <el-form-item label="优先级">
          <el-radio-group v-model="createForm.priority">
            <el-radio :value="1">一般</el-radio>
            <el-radio :value="2">重要</el-radio>
            <el-radio :value="3">紧急</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="createForm.description" type="textarea" :rows="3" placeholder="问题描述" />
        </el-form-item>
        <el-form-item label="公司"><el-input v-model="createForm.companyCode" placeholder="公司编码（可空）" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>

    <!-- 派单 -->
    <el-dialog v-model="dispatchVisible" title="工单派单" width="440px">
      <el-alert :title="current?.orderNo + '  ' + current?.title" type="info" :closable="false" style="margin-bottom: 14px" />
      <el-form ref="dispatchFormRef" :model="dispatchForm" :rules="dispatchRules" label-width="80px">
        <el-form-item label="处理人" prop="handler">
          <el-select v-model="dispatchForm.handler" filterable allow-create default-first-option
            placeholder="选择或输入维修人员" style="width: 100%">
            <el-option v-for="s in staffOptions" :key="s.userName" :label="operatorLabel(s)" :value="s.userName" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dispatchVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitDispatch">确认派单</el-button>
      </template>
    </el-dialog>

    <!-- 完成 -->
    <el-dialog v-model="finishVisible" title="完成工单" width="440px">
      <el-form label-width="80px">
        <el-form-item label="处理结果">
          <el-input v-model="finishResult" type="textarea" :rows="3" placeholder="填写处理结果，如：已更换表阀并现场复核" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="finishVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitFinish">确认完成</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import * as echarts from '@/utils/echarts'
import { Search, Plus } from '@element-plus/icons-vue'
import { pageOrders, createOrder, dispatchOrder, finishOrder, orderStats, orderTimeliness, orderTimelinessTrend, exportOrders, type RepairOrder, type OrderTimeliness } from '@/api/workorder'
// 备案（T1 Step 10 编译门）：operators.ts 已随砍除清单删除——getOperatorOptions 平移安置于 api/user.ts（直调 /system/user/page），Task 5 页面甄别复核
import { getOperatorOptions, type OperatorOption } from '@/api/user'

const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  status: undefined as number | undefined,
  orderType: undefined as number | undefined
})
const list = ref<RepairOrder[]>([])
const total = ref(0)
const loading = ref(false)
const stats = ref({ pending: 0, processing: 0, finished: 0, todayNew: 0 })
const timeliness = ref<OrderTimeliness>({
  dispatchedCount: 0, avgDispatchHours: 0, finishedCount: 0,
  avgFinishHours: 0, within24Rate: null, over48Unfinished: 0
})

const createVisible = ref(false)
const createFormRef = ref()
const createForm = reactive<RepairOrder>({ orderType: 1, title: '', priority: 1, description: '', companyCode: '' })
const createRules = {
  title: [{ required: true, message: '标题不能为空', trigger: 'blur' }]
}

const dispatchVisible = ref(false)
const dispatchFormRef = ref()
const dispatchForm = reactive({ handler: '' })
const dispatchRules = {
  handler: [{ required: true, message: '处理人不能为空', trigger: 'blur' }]
}
const current = ref<RepairOrder | null>(null)

const finishVisible = ref(false)
const finishResult = ref('')
const submitting = ref(false)
const exporting = ref(false)
const staffOptions = ref<OperatorOption[]>([])
const trendRef = ref<HTMLDivElement>()
let trendChart: echarts.ECharts | null = null

async function loadTrend() {
  const res = await orderTimelinessTrend(14)
  if (res.code === 200 && res.data) {
    await nextTick()
    if (!trendChart && trendRef.value) trendChart = echarts.init(trendRef.value)
    if (trendChart) {
      trendChart.setOption({
        tooltip: { trigger: 'axis' },
        legend: { data: ['新增', '完成', '平均完成时长(h)'], top: 0, right: 8 },
        grid: { left: 8, right: 44, top: 30, bottom: 4, containLabel: true },
        xAxis: { type: 'category', data: res.data.map(p => p.date), axisLabel: { fontSize: 11 } },
        yAxis: [
          { type: 'value', minInterval: 1 },
          { type: 'value', name: 'h', axisLabel: { formatter: '{value}h' } }
        ],
        series: [
          { name: '新增', type: 'bar', data: res.data.map(p => p.created), itemStyle: { color: '#1684fc' }, barWidth: 14 },
          { name: '完成', type: 'bar', data: res.data.map(p => p.finished), itemStyle: { color: '#67c23a' } },
          { name: '平均完成时长(h)', type: 'line', yAxisIndex: 1, smooth: true,
            data: res.data.map(p => p.avgFinishHours), itemStyle: { color: '#f56c6c' }, lineStyle: { width: 3 } }
        ]
      })
    }
  }
}

function operatorLabel(s: OperatorOption) {
  return s.roleName ? `${s.userName}（${s.roleName}）` : s.userName
}

function typeText(t: number) {
  return t === 2 ? '现场复核' : t === 3 ? '催缴协办' : '故障维修'
}
function levelText(l: number) {
  return l === 3 ? '紧急' : l === 2 ? '重要' : '一般'
}
function levelType(l: number) {
  return l === 3 ? 'danger' : l === 2 ? 'warning' : 'info'
}
function statusText(s: number) {
  return s === 1 ? '处理中' : s === 2 ? '已完成' : '待派单'
}
function statusType(s: number) {
  return s === 1 ? 'warning' : s === 2 ? 'success' : 'danger'
}

async function loadData() {
  loading.value = true
  try {
    const params: any = { current: query.current, size: query.size }
    if (query.keyword) params.keyword = query.keyword
    if (query.status !== undefined) params.status = query.status
    if (query.orderType !== undefined) params.orderType = query.orderType
    const res = await pageOrders(params)
    if (res.code === 200) {
      list.value = res.data?.records || []
      total.value = Number(res.data?.total) || 0
    }
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  const res = await orderStats()
  if (res.code === 200 && res.data) stats.value = res.data
  const tl = await orderTimeliness()
  if (tl.code === 200 && tl.data) timeliness.value = tl.data
}

async function handleExport() {
  exporting.value = true
  try {
    // T5：导出收敛 api 层（exportOrders→downloadGet blob 直连 /api/ops/workorder/export），
    // params 与 page 同形（status/orderType/keyword，可空）——WorkOrderController L74~77 实码
    await exportOrders({
      status: query.status, orderType: query.orderType, keyword: query.keyword || undefined
    })
  } finally {
    exporting.value = false
  }
}

function openCreate() {
  Object.assign(createForm, { orderType: 1, title: '', priority: 1, description: '', companyCode: '', alarmId: null })
  createVisible.value = true
}

async function submitCreate() {
  if (!createFormRef.value) return
  await createFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    submitting.value = true
    try {
      const res = await createOrder({ ...createForm })
      if (res.code === 200) {
        ElMessage.success('工单已创建')
        createVisible.value = false
        await Promise.all([loadData(), loadStats()])
      }
    } finally {
      submitting.value = false
    }
  })
}

function openDispatch(row: RepairOrder) {
  current.value = row
  dispatchForm.handler = ''
  getOperatorOptions().then(res => {
    if (res.code === 200) staffOptions.value = res.data || []
  }).catch(() => {})
  dispatchVisible.value = true
}

async function submitDispatch() {
  const order = current.value
  if (!dispatchFormRef.value || !order) return
  await dispatchFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    submitting.value = true
    try {
      const res = await dispatchOrder(order.id!, dispatchForm.handler)
      if (res.code === 200) {
        ElMessage.success('派单成功')
        dispatchVisible.value = false
        await Promise.all([loadData(), loadStats()])
      }
    } finally {
      submitting.value = false
    }
  })
}

function openFinish(row: RepairOrder) {
  current.value = row
  finishResult.value = ''
  finishVisible.value = true
}

async function submitFinish() {
  const order = current.value
  if (!order) return
  submitting.value = true
  try {
    const res = await finishOrder(order.id!, finishResult.value)
    if (res.code === 200) {
      ElMessage.success('工单已完成')
      finishVisible.value = false
      await Promise.all([loadData(), loadStats()])
    }
  } finally {
    submitting.value = false
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

onMounted(() => {
  loadData()
  loadStats()
  loadTrend()
  window.addEventListener('resize', onResize)
})
function onResize() { trendChart?.resize() }
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  trendChart?.dispose()
})
</script>

<style scoped>
.workorder-container { padding: 16px; }
.stat-row { margin-bottom: 16px; }
.stat-card {
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 12px 0;
  text-align: center;
  border-top: 3px solid var(--el-color-primary);
}
.stat-card.danger { border-top-color: #f56c6c; }
.stat-card.warn { border-top-color: #e6a23c; }
.stat-card.ok { border-top-color: #67c23a; }
.stat-value { font-size: 24px; font-weight: 700; color: #303133; }
.stat-label { font-size: 13px; color: #909399; margin-top: 2px; }

/* 时效分析卡 */
.time-card {
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 10px 0;
  text-align: center;
}
.time-value { font-size: 22px; font-weight: 700; color: #303133; }
.time-card.bad .time-value { color: #f56c6c; }
.time-unit { font-size: 13px; font-weight: 400; color: #909399; }
.time-label { font-size: 12px; color: #909399; margin-top: 2px; }
.trend-chart { width: 100%; height: 300px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.filter-form { margin-bottom: 4px; }
.order-title { font-weight: 600; color: #303133; }
.order-desc { font-size: 12px; color: #909399; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.result-text { font-size: 12px; color: #909399; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; display: inline-block; max-width: 130px; }
</style>
