<template>
  <div class="alarm-container">
    <!-- 统计卡（可点击筛选） -->
    <div class="stat-row">
      <div
        v-for="card in statCards"
        :key="card.type"
        class="stat-card"
        :class="[card.color, { active: isActive(card) }]"
        @click="onCardClick(card)"
      >
        <div class="stat-value">{{ card.value }}</div>
        <div class="stat-label">{{ card.label }}</div>
      </div>
    </div>

    <!-- 处理时效分析 -->
    <div class="stat-row" style="display: flex; gap: 12px; margin-bottom: 16px;">
      <div class="time-card" style="flex: 1;"><div class="time-value">{{ timeliness.avgHandleHours }}<span class="time-unit">h</span></div><div class="time-label">平均处理时长</div></div>
      <div class="time-card" style="flex: 1;"><div class="time-value">{{ timeliness.within24Rate ?? '-' }}<span class="time-unit">%</span></div><div class="time-label">24h 内处理率</div></div>
      <div class="time-card" style="flex: 1;"><div class="time-value">{{ timeliness.over48Pending }}</div><div class="time-label">超48h未处理</div></div>
      <div class="time-card" style="flex: 1;"><div class="time-value">{{ timeliness.handledCount }}</div><div class="time-label">已闭环报警</div></div>
    </div>

    <el-card>
      <template #header>
        <div class="card-header">
          <span>
            报警中心
            <span class="header-tip">每 5 分钟自动扫描一次，也可手动扫描</span>
          </span>
          <div>
            <el-button v-perms="'ops:alarm:export'" type="warning" :loading="exporting" @click="handleExport">导出 Excel</el-button>
            <el-button v-perms="'ops:alarm:scan'" type="primary" :loading="scanning" :icon="Refresh" @click="handleScan">立即扫描</el-button>
          </div>
        </div>
      </template>

      <el-form :model="query" inline class="filter-form" @submit.prevent="onSearch">
        <el-form-item label="级别">
          <el-select v-model="query.level" placeholder="全部级别" clearable style="width: 120px" @change="onSearch">
            <el-option label="一般" :value="1" />
            <el-option label="重要" :value="2" />
            <el-option label="紧急" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px" @change="onSearch">
            <el-option label="未处理" :value="0" />
            <el-option label="已处理" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="onSearch">查询</el-button>
          <el-button :icon="RefreshLeft" @click="onReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table
        :data="list"
        stripe
        v-loading="loading"
        border
        :row-class-name="rowClassName"
      >
        <el-table-column label="级别" width="72" align="center">
          <template #default="{ row }">
            <el-tag :type="levelType(row.level)" size="small" effect="dark" round>
              {{ levelText(row.level) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="104" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="levelType(row.level)" effect="plain">{{ typeText(row.alarmType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="报警内容" min-width="260">
          <template #default="{ row }">
            <div class="alarm-title">{{ row.title }}</div>
            <div class="alarm-content">{{ row.content }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="companyCode" label="公司" width="80" align="center" />
        <el-table-column label="状态" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 0 ? 'danger' : 'success'" size="small" effect="light">
              {{ row.status === 0 ? '未处理' : '已处理' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="处理人 / 时间" width="150">
          <template #default="{ row }">
            <template v-if="row.status === 1">
              <div class="alarm-title">{{ handlerDisplay(row) }}</div>
              <div class="alarm-content">{{ fmtTime(row.handleTime) }}</div>
            </template>
            <span v-else class="alarm-content">-</span>
          </template>
        </el-table-column>
        <el-table-column label="报警时间" width="152">
          <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right" align="center">
          <template #default="{ row }">
            <template v-if="row.status === 0">
              <el-button v-perms="'ops:alarm:handle'" link type="primary" @click="openHandle(row)">处理</el-button>
              <el-button v-perms="'ops:workorder:create'" link type="warning" @click="openToOrder(row)">转工单</el-button>
            </template>
            <span v-else>-</span>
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

    <!-- 转工单弹窗 -->
    <el-dialog v-model="toOrderVisible" title="报警转工单" width="500px">
      <el-alert :title="currentAlarm?.title" :description="currentAlarm?.content" type="warning" :closable="false" style="margin-bottom: 14px" />
      <el-form ref="toOrderFormRef" :model="toOrderForm" :rules="toOrderRules" label-width="80px">
        <el-form-item label="工单类型">
          <el-select v-model="toOrderForm.orderType" style="width: 100%">
            <el-option label="故障维修" :value="1" />
            <el-option label="现场复核" :value="2" />
            <el-option label="催缴协办" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="工单标题" prop="title">
          <el-input v-model="toOrderForm.title" maxlength="60" />
        </el-form-item>
        <el-form-item label="优先级">
          <el-radio-group v-model="toOrderForm.priority">
            <el-radio :value="1">一般</el-radio>
            <el-radio :value="2">重要</el-radio>
            <el-radio :value="3">紧急</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="问题描述">
          <el-input v-model="toOrderForm.description" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <div class="change-tip">转工单后本报警自动闭环（备注"已转工单"），由工单流程跟进处置。</div>
      <template #footer>
        <el-button @click="toOrderVisible = false">取消</el-button>
        <el-button type="primary" :loading="toOrdering" @click="submitToOrder">确认转工单</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="handleVisible" title="处理报警" width="480px">
      <el-alert :title="currentAlarm?.title" :description="currentAlarm?.content" type="warning" :closable="false" style="margin-bottom: 16px" />
      <el-form label-width="80px">
        <el-form-item label="处理备注">
          <el-input v-model="handleRemark" type="textarea" :rows="3" placeholder="填写处理措施，如：已现场复核读数 / 已电话催缴" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="handleVisible = false">取消</el-button>
        <el-button type="primary" :loading="handling" @click="submitHandle">确认处理</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { Search, Refresh, RefreshLeft } from '@element-plus/icons-vue'
import { pageAlarms, alarmStats, scanAlarms, handleAlarm, alarmTimeliness, exportAlarms, type Alarm, type AlarmTimeliness } from '@/api/alarm'
import { createOrder } from '@/api/workorder'

const query = reactive({
  current: 1,
  size: 10,
  alarmType: '',
  level: undefined as number | undefined,
  status: undefined as number | undefined
})
const list = ref<Alarm[]>([])
const total = ref(0)
const loading = ref(false)
const scanning = ref(false)
const stats = ref<{ total: number; byType: Record<string, number> }>({ total: 0, byType: {} })
const timeliness = ref<AlarmTimeliness>({
  handledCount: 0, avgHandleHours: 0, within24Rate: null, over48Pending: 0, byLevel: []
})

const handleVisible = ref(false)
const handling = ref(false)
const handleRemark = ref('')
const currentAlarm = ref<Alarm | null>(null)
const exporting = ref(false)

async function handleExport() {
  exporting.value = true
  try {
    // T5：导出收敛 api 层（exportAlarms→downloadGet blob 直连 /api/ops/alarm/export），
    // params 与 page 同形（alarmType/level/status，可空）——AlarmController L84~87 实码
    await exportAlarms({
      alarmType: query.alarmType || undefined,
      level: query.level, status: query.status
    })
  } finally {
    exporting.value = false
  }
}

/* ---------- 报警转工单 ---------- */
const toOrderVisible = ref(false)
const toOrdering = ref(false)
const toOrderFormRef = ref()
const toOrderForm = reactive({
  orderType: 2 as number,
  title: '',
  priority: 1 as number,
  description: '',
  companyCode: ''
})
const toOrderRules = {
  title: [{ required: true, message: '工单标题不能为空', trigger: 'blur' }]
}

/** 报警类型 → 默认工单类型 */
function defaultOrderType(t: string) {
  if (t === 'METER_ANOMALY') return 2      // 现场复核
  if (t === 'BILL_OVERDUE' || t === 'IC_LOW_BALANCE') return 3  // 催缴协办
  return 1                                  // 对账差异等 → 故障维修（核查）
}

function openToOrder(row: Alarm) {
  currentAlarm.value = row
  Object.assign(toOrderForm, {
    orderType: defaultOrderType(row.alarmType),
    title: row.title || '',
    priority: row.level || 1,
    description: row.content || '',
    companyCode: row.companyCode || ''
  })
  toOrderVisible.value = true
}

async function submitToOrder() {
  const alarm = currentAlarm.value
  if (!toOrderFormRef.value || !alarm) return
  await toOrderFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    toOrdering.value = true
    try {
      const res = await createOrder({
        alarmId: alarm.id,
        orderType: toOrderForm.orderType,
        title: toOrderForm.title,
        priority: toOrderForm.priority,
        description: toOrderForm.description,
        companyCode: toOrderForm.companyCode
      })
      if (res.code === 200) {
        ElMessage.success(`已转工单：${(res.data as any)?.orderNo || ''}`)
        toOrderVisible.value = false
        await Promise.all([loadData(), loadStats()])
      }
    } finally {
      toOrdering.value = false
    }
  })
}

/** 统计卡定义：点击即按类型筛选（总量卡点击恢复全部） */
const statCards = computed(() => [
  { type: 'ALL', label: '未处理报警', value: stats.value.total, color: 'danger' },
  { type: 'METER_ANOMALY', label: '抄表异常', value: stats.value.byType.METER_ANOMALY || 0, color: 'warning' },
  { type: 'BILL_OVERDUE', label: '账单逾期', value: stats.value.byType.BILL_OVERDUE || 0, color: 'warning' },
  { type: 'RECONCILE_DIFF', label: '对账差异', value: stats.value.byType.RECONCILE_DIFF || 0, color: 'danger' },
  { type: 'IC_LOW_BALANCE', label: 'IC卡低余额', value: stats.value.byType.IC_LOW_BALANCE || 0, color: 'info' }
])

function isActive(card: { type: string }) {
  return card.type === 'ALL' ? !query.alarmType : query.alarmType === card.type
}

function onCardClick(card: { type: string }) {
  if (card.type === 'ALL') {
    query.alarmType = ''
  } else {
    query.alarmType = query.alarmType === card.type ? '' : card.type
  }
  query.current = 1
  loadData()
}

function levelText(l: number) {
  return l === 3 ? '紧急' : l === 2 ? '重要' : '一般'
}
function levelType(l: number) {
  return l === 3 ? 'danger' : l === 2 ? 'warning' : 'info'
}
function typeText(t: string) {
  const map: Record<string, string> = {
    METER_ANOMALY: '抄表异常',
    BILL_OVERDUE: '账单逾期',
    RECONCILE_DIFF: '对账差异',
    IC_LOW_BALANCE: 'IC卡低余额'
  }
  return map[t] || t
}

/** 处理人展示：仅显示职位，无职位时回退用户名 */
function handlerDisplay(row: Alarm) {
  if (!row.handler) return '-'
  return row.handlerRole || row.handler
}

/** ISO 时间转 YYYY-MM-DD HH:mm:ss */
function fmtTime(v?: string) {
  return v ? v.replace('T', ' ').slice(0, 19) : '-'
}

/** 紧急且未处理的行高亮 */
function rowClassName({ row }: { row: Alarm }) {
  return row.status === 0 && row.level === 3 ? 'row-critical-open' : ''
}

async function loadData() {
  loading.value = true
  try {
    const params: any = { current: query.current, size: query.size }
    if (query.alarmType) params.alarmType = query.alarmType
    if (query.level !== undefined) params.level = query.level
    if (query.status !== undefined) params.status = query.status
    const res = await pageAlarms(params)
    if (res.code === 200) {
      list.value = res.data?.records || []
      total.value = Number(res.data?.total) || 0
    }
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  const res = await alarmStats()
  if (res.code === 200 && res.data) {
    stats.value = res.data
  }
  const tl = await alarmTimeliness()
  if (tl.code === 200 && tl.data) timeliness.value = tl.data
}

async function handleScan() {
  scanning.value = true
  try {
    const res = await scanAlarms()
    if (res.code === 200) {
      const d = res.data || {}
      const created = Object.values(d).reduce((a: number, b: any) => a + (b || 0), 0)
      ElMessage.success(created > 0 ? `扫描完成，新增 ${created} 条报警` : '扫描完成，未发现新报警')
      await Promise.all([loadData(), loadStats()])
    }
  } finally {
    scanning.value = false
  }
}

function openHandle(row: Alarm) {
  currentAlarm.value = row
  handleRemark.value = ''
  handleVisible.value = true
}

async function submitHandle() {
  if (!currentAlarm.value) return
  handling.value = true
  try {
    const res = await handleAlarm(currentAlarm.value.id, handleRemark.value)
    if (res.code === 200) {
      ElMessage.success('处理完成')
      handleVisible.value = false
      await Promise.all([loadData(), loadStats()])
    }
  } finally {
    handling.value = false
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

function onReset() {
  query.alarmType = ''
  query.level = undefined
  query.status = undefined
  query.current = 1
  loadData()
}

onMounted(() => {
  loadData()
  loadStats()
})
</script>

<style scoped>
.alarm-container { padding: 16px; }

/* 统计卡：等宽 flex，点击筛选 */
.stat-row { display: flex; gap: 12px; margin-bottom: 16px; }
.stat-card {
  flex: 1;
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 14px 0;
  text-align: center;
  cursor: pointer;
  transition: all 0.2s;
  border-top: 3px solid transparent;
}
.stat-card:hover { box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08); }
.stat-card .stat-value { font-size: 26px; font-weight: 700; color: #303133; line-height: 1.2; }
.stat-card .stat-label { font-size: 13px; color: #909399; margin-top: 4px; }
.stat-card.danger { border-top-color: #f56c6c; }
.stat-card.danger .stat-value { color: #f56c6c; }
.stat-card.warning { border-top-color: #e6a23c; }
.stat-card.warning .stat-value { color: #e6a23c; }
.stat-card.info { border-top-color: #909399; }
.stat-card.info .stat-value { color: #909399; }
.stat-card.active { background: #ecf5ff; border-color: #409eff; }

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

.card-header { display: flex; justify-content: space-between; align-items: center; }
.header-tip { font-size: 12px; color: #c0c4cc; margin-left: 8px; }
.filter-form { margin-bottom: 4px; }

/* 表格内容双行展示 */
.alarm-title { font-weight: 600; color: #303133; line-height: 1.5; }
.alarm-content { font-size: 12px; color: #909399; line-height: 1.5; overflow: hidden; text-overflow: ellipsis; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }

/* 紧急未处理行浅红高亮 */
:deep(.row-critical-open) { background: #fef0f0 !important; }
:deep(.row-critical-open td.el-table__cell) { background: transparent; }
</style>
