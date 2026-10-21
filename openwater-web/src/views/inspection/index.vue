<template>
  <div class="inspection-container">
    <el-row :gutter="12" class="stat-row">
      <el-col :span="6"><div class="stat-card"><div class="stat-value">{{ stats.total }}</div><div class="stat-label">巡检任务总数</div></div></el-col>
      <el-col :span="6"><div class="stat-card warn"><div class="stat-value">{{ stats.pending }}</div><div class="stat-label">待巡检</div></div></el-col>
      <el-col :span="6"><div class="stat-card ok"><div class="stat-value">{{ stats.finished }}</div><div class="stat-label">已完成</div></div></el-col>
      <el-col :span="6"><div class="stat-card bad"><div class="stat-value">{{ stats.abnormal }}</div><div class="stat-label">异常上报</div></div></el-col>
    </el-row>

    <!-- 巡检趋势（近14天） -->
    <el-card style="margin-bottom: 16px">
      <template #header><span>巡检趋势（近 14 天：新增 / 完成 / 异常上报）</span></template>
      <div ref="trendRef" class="trend-chart" />
    </el-card>

    <el-card>
      <template #header>
        <div class="card-header">
          <span>巡检管理</span>
          <div>
            <el-button v-perms="'ops:inspection:export'" type="warning" :loading="exporting" @click="handleExport">导出 Excel</el-button>
            <el-button v-perms="'ops:inspection:create'" type="primary" :icon="Plus" @click="openCreate">新建巡检任务</el-button>
          </div>
        </div>
      </template>

      <el-form :model="query" inline class="filter-form" @submit.prevent="onSearch">
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="单号 / 巡检人 / 位置" clearable style="width: 180px" @keyup.enter="onSearch" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="query.inspectType" placeholder="全部" clearable style="width: 120px" @change="onSearch">
            <el-option label="管网巡检" :value="1" />
            <el-option label="表井巡检" :value="2" />
            <el-option label="大表核查" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px" @change="onSearch">
            <el-option label="待巡检" :value="0" />
            <el-option label="已完成" :value="1" />
            <el-option label="异常上报" :value="2" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="onSearch">查询</el-button>
        </el-form-item>
      </el-form>

      <el-table :data="list" stripe v-loading="loading" border>
        <el-table-column prop="inspectNo" label="巡检单号" width="160" />
        <el-table-column label="类型" width="96" align="center">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ typeText(row.inspectType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="address" label="巡检区域/位置" min-width="170" show-overflow-tooltip />
        <el-table-column prop="companyCode" label="公司" width="86" align="center" />
        <el-table-column prop="inspector" label="巡检人" width="90" />
        <el-table-column label="计划日期" width="105" align="center">
          <template #default="{ row }">{{ (row.planDate || '').slice(0, 10) || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="96" align="center">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="结果 / 工单" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="row.status === 1">{{ row.result || '-' }}</span>
            <span v-else-if="row.status === 2" class="abnormal-text">{{ row.abnormalDesc }}</span>
            <span v-else>-</span>
            <el-tag v-if="row.orderNo" size="small" type="warning" effect="plain" style="margin-left: 4px">{{ row.orderNo }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right" align="center">
          <template #default="{ row }">
            <template v-if="row.status === 0">
              <el-button v-perms="'ops:inspection:finish'" link type="success" @click="openFinish(row)">完成</el-button>
              <el-button v-perms="'ops:inspection:report-abnormal'" link type="danger" @click="openAbnormal(row)">异常上报</el-button>
            </template>
            <span v-else>-</span>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="query.current"
        v-model:page-size="query.size"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadData"
        @size-change="loadData"
        style="margin-top: 16px"
      />
    </el-card>

    <!-- 新建巡检任务 -->
    <el-dialog v-model="createVisible" title="新建巡检任务" width="500px">
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="90px">
        <el-form-item label="巡检类型">
          <el-select v-model="createForm.inspectType" style="width: 100%">
            <el-option label="管网巡检" :value="1" />
            <el-option label="表井巡检" :value="2" />
            <el-option label="大表核查" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="巡检区域" prop="address">
          <el-input v-model="createForm.address" placeholder="如：HQ001 片区建设路沿线" />
        </el-form-item>
        <el-form-item label="巡检人">
          <el-select v-model="createForm.inspector" filterable allow-create default-first-option
            placeholder="选择或输入巡检人员" style="width: 100%">
            <el-option v-for="s in staffOptions" :key="s.userName" :label="s.roleName ? `${s.userName}（${s.roleName}）` : s.userName" :value="s.userName" />
          </el-select>
        </el-form-item>
        <el-form-item label="计划日期">
          <el-date-picker v-model="createForm.planDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="公司编码"><el-input v-model="createForm.companyCode" placeholder="如 HQ001" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>

    <!-- 完成登记 -->
    <el-dialog v-model="finishVisible" title="完成巡检" width="440px">
      <el-form label-width="80px">
        <el-form-item label="巡检结果">
          <el-input v-model="finishResult" type="textarea" :rows="3" placeholder="如：管线无泄漏、表井完好" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="finishVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitFinish">确认完成</el-button>
      </template>
    </el-dialog>

    <!-- 异常上报 -->
    <el-dialog v-model="abnormalVisible" title="巡检异常上报" width="460px">
      <el-alert title="异常上报将自动创建「故障维修」工单并进入派单流程" type="warning" :closable="false" style="margin-bottom: 14px" />
      <el-form ref="abnormalFormRef" :model="abnormalForm" :rules="abnormalRules" label-width="80px">
        <el-form-item label="异常描述" prop="desc">
          <el-input v-model="abnormalForm.desc" type="textarea" :rows="3" placeholder="如：DN200 管道疑似渗漏，地面沉降" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="abnormalVisible = false">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="submitAbnormal">上报异常</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import * as echarts from '@/utils/echarts'
import { Search, Plus } from '@element-plus/icons-vue'
import { pageInspections, createInspection, finishInspection, reportAbnormal, inspectionStats, inspectionTrend, exportInspections, type Inspection } from '@/api/inspection'
// 备案（T1 Step 10 编译门）：operators.ts 已随砍除清单删除——getOperatorOptions 平移安置于 api/user.ts（直调 /system/user/page），Task 5 页面甄别复核
import { getOperatorOptions, type OperatorOption } from '@/api/user'

const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  inspectType: undefined as number | undefined,
  status: undefined as number | undefined
})
const list = ref<Inspection[]>([])
const total = ref(0)
const loading = ref(false)
const stats = ref({ total: 0, pending: 0, finished: 0, abnormal: 0 })

const createVisible = ref(false)
const createFormRef = ref()
const createForm = reactive<any>({ inspectType: 1, address: '', inspector: '', planDate: '', companyCode: '' })
const createRules = {
  address: [{ required: true, message: '巡检区域不能为空', trigger: 'blur' }]
}

const finishVisible = ref(false)
const finishResult = ref('')
const abnormalVisible = ref(false)
const abnormalFormRef = ref()
const abnormalForm = reactive({ desc: '' })
const abnormalRules = {
  desc: [{ required: true, message: '异常描述不能为空', trigger: 'blur' }]
}
const current = ref<Inspection | null>(null)
const submitting = ref(false)
const exporting = ref(false)
const staffOptions = ref<OperatorOption[]>([])
const trendRef = ref<HTMLDivElement>()
let trendChart: echarts.ECharts | null = null

async function loadTrend() {
  const res = await inspectionTrend(14)
  if (res.code === 200 && res.data) {
    await nextTick()
    if (!trendChart && trendRef.value) trendChart = echarts.init(trendRef.value)
    if (trendChart) {
      trendChart.setOption({
        tooltip: { trigger: 'axis' },
        legend: { data: ['新增', '完成', '异常上报'], top: 0, right: 8 },
        grid: { left: 8, right: 16, top: 30, bottom: 4, containLabel: true },
        xAxis: { type: 'category', data: res.data.map(p => p.date), axisLabel: { fontSize: 11 } },
        yAxis: { type: 'value', minInterval: 1 },
        series: [
          { name: '新增', type: 'bar', data: res.data.map(p => p.created), itemStyle: { color: '#1684fc' }, barWidth: 16 },
          { name: '完成', type: 'bar', data: res.data.map(p => p.finished), itemStyle: { color: '#67c23a' } },
          { name: '异常上报', type: 'bar', data: res.data.map(p => p.abnormal), itemStyle: { color: '#f56c6c' } }
        ]
      })
    }
  }
}

function typeText(t: number) {
  return t === 2 ? '表井巡检' : t === 3 ? '大表核查' : '管网巡检'
}
function statusText(s: number) {
  return s === 1 ? '已完成' : s === 2 ? '异常上报' : '待巡检'
}
function statusType(s: number) {
  return s === 1 ? 'success' : s === 2 ? 'danger' : 'warning'
}

async function loadData() {
  loading.value = true
  try {
    const params: any = { current: query.current, size: query.size }
    if (query.keyword) params.keyword = query.keyword
    if (query.inspectType !== undefined) params.inspectType = query.inspectType
    if (query.status !== undefined) params.status = query.status
    const res = await pageInspections(params)
    if (res.code === 200) {
      list.value = res.data?.records || []
      total.value = Number(res.data?.total) || 0
    }
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  const res = await inspectionStats()
  if (res.code === 200 && res.data) stats.value = res.data
}

function openCreate() {
  Object.assign(createForm, { inspectType: 1, address: '', inspector: '', planDate: new Date().toISOString().slice(0, 10), companyCode: '' })
  getOperatorOptions().then(res => {
    if (res.code === 200) staffOptions.value = res.data || []
  }).catch(() => {})
  createVisible.value = true
}

async function handleExport() {
  exporting.value = true
  try {
    // T5：导出收敛 api 层（exportInspections→downloadGet blob 直连 /api/ops/inspection/export），
    // params 与 page 同形（inspectType/status/keyword，可空）——InspectionController L231~234 实码
    await exportInspections({
      inspectType: query.inspectType, status: query.status, keyword: query.keyword || undefined
    })
  } finally {
    exporting.value = false
  }
}

async function submitCreate() {
  if (!createFormRef.value) return
  await createFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    submitting.value = true
    try {
      const res = await createInspection({ ...createForm })
      if (res.code === 200) {
        ElMessage.success('巡检任务已创建')
        createVisible.value = false
        await Promise.all([loadData(), loadStats()])
      }
    } finally {
      submitting.value = false
    }
  })
}

function openFinish(row: Inspection) {
  current.value = row
  finishResult.value = ''
  finishVisible.value = true
}

async function submitFinish() {
  if (!current.value) return
  submitting.value = true
  try {
    const res = await finishInspection(current.value.id!, finishResult.value)
    if (res.code === 200) {
      ElMessage.success('巡检已完成')
      finishVisible.value = false
      await Promise.all([loadData(), loadStats()])
    }
  } finally {
    submitting.value = false
  }
}

function openAbnormal(row: Inspection) {
  current.value = row
  abnormalForm.desc = ''
  abnormalVisible.value = true
}

async function submitAbnormal() {
  const inspection = current.value
  if (!abnormalFormRef.value || !inspection) return
  await abnormalFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    submitting.value = true
    try {
      const res = await reportAbnormal(inspection.id!, abnormalForm.desc)
      if (res.code === 200) {
        ElMessage.success(`异常已上报，联动工单：${(res.data as any)?.orderNo || ''}`)
        abnormalVisible.value = false
        await Promise.all([loadData(), loadStats()])
      }
    } finally {
      submitting.value = false
    }
  })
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
.inspection-container { padding: 16px; }
.stat-row { margin-bottom: 16px; }
.stat-card {
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 12px 0;
  text-align: center;
  border-top: 3px solid var(--el-color-primary);
}
.stat-card.warn { border-top-color: #e6a23c; }
.stat-card.ok { border-top-color: #67c23a; }
.stat-card.bad { border-top-color: #f56c6c; }
.stat-card.bad .stat-value { color: #f56c6c; }
.stat-value { font-size: 24px; font-weight: 700; color: #303133; }
.stat-label { font-size: 13px; color: #909399; margin-top: 2px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.filter-form { margin-bottom: 4px; }
.abnormal-text { color: #f56c6c; font-size: 12px; }
.trend-chart { width: 100%; height: 300px; }
</style>
