<template>
  <div class="dataaccess-container">
    <el-tabs v-model="activeTab" style="margin-bottom: 16px">
      <el-tab-pane label="接入监控" name="monitor" />
      <el-tab-pane label="字段映射配置" name="mapping" />
      <el-tab-pane label="数据血缘" name="lineage" />
    </el-tabs>
    <el-card v-if="activeTab === 'mapping'" style="margin-bottom:16px">
      <template #header><div class="card-header"><span>字段映射配置</span><el-button type="primary" @click="addMapping">新增</el-button></div></template>
      <div class="mapping-filter"><el-input v-model="mappingQuery.protocol" placeholder="协议" clearable /><el-input v-model="mappingQuery.dataType" placeholder="数据类型" clearable /><el-button @click="loadMappings">查询</el-button></div>
      <el-table :data="mappings" border stripe>
        <el-table-column prop="protocol" label="protocol" width="110" />
        <el-table-column prop="dataType" label="dataType" width="110" />
        <el-table-column prop="sourceField" label="sourceField"><template #default="{row}"><el-input v-model="row.sourceField" /></template></el-table-column>
        <el-table-column prop="targetField" label="targetField"><template #default="{row}"><el-input v-model="row.targetField" /></template></el-table-column>
        <el-table-column prop="transform" label="transform" width="130"><template #default="{row}"><el-select v-model="row.transform"><el-option v-for="t in transforms" :key="t" :label="t" :value="t" /></el-select></template></el-table-column>
        <el-table-column label="enabled" width="100"><template #default="{row}"><el-switch v-model="row.enabled" :active-value="1" :inactive-value="0" @change="toggleMapping(row)" /></template></el-table-column>
        <el-table-column label="操作" width="100"><template #default="{row}"><el-button link type="primary" @click="saveMapping(row)">保存</el-button></template></el-table-column>
      </el-table>
      <el-pagination v-model:current-page="mappingQuery.current" v-model:page-size="mappingQuery.size" :total="mappingTotal" layout="total, prev, pager, next" @current-change="loadMappings" />
    </el-card>
    <el-card v-else-if="activeTab === 'lineage'" style="margin-bottom:16px">
      <template #header><span>数据血缘</span></template>
      <div class="mapping-filter"><el-input v-model="lineageQuery.batchNo" placeholder="批次号" clearable /><el-input v-model="lineageQuery.companyCode" placeholder="公司编码" clearable /><el-button type="primary" @click="loadLineage">查询</el-button></div>
      <el-steps v-if="lineage.length" direction="vertical" :active="lineage.length">
        <el-step v-for="item in lineage" :key="item.id" :title="nodeText(item.nodeNo) + (item.targetBizNo ? ' / ' + item.targetBizNo : '')" :description="item.failReason || (item.status === 0 ? '成功' : '失败')" :status="item.status === 1 ? 'error' : 'success'" />
      </el-steps>
      <el-empty v-else description="暂无链路记录" />
    </el-card>
    <!-- 接入质量监控 -->
    <el-card style="margin-bottom: 16px">
      <template #header>
        <div class="card-header">
          <span>接入质量监控（近 {{ quality.days }} 天）</span>
          <el-select v-model="qualityDays" style="width: 110px" @change="loadQuality">
            <el-option label="近 7 天" :value="7" />
            <el-option label="近 14 天" :value="14" />
            <el-option label="近 30 天" :value="30" />
          </el-select>
        </div>
      </template>

      <el-row :gutter="12" class="quality-cards">
        <el-col :span="5"><div class="q-card"><div class="q-value">{{ quality.summary.total }}</div><div class="q-label">接入批次数</div></div></el-col>
        <el-col :span="5"><div class="q-card ok"><div class="q-value">{{ quality.summary.success }}</div><div class="q-label">成功批次</div></div></el-col>
        <el-col :span="5"><div class="q-card bad"><div class="q-value">{{ quality.summary.failed }}</div><div class="q-label">失败批次</div></div></el-col>
        <el-col :span="4"><div class="q-card"><div class="q-value">{{ quality.summary.successRate ?? '-' }}<span class="q-unit">%</span></div><div class="q-label">成功率</div></div></el-col>
        <el-col :span="5"><div class="q-card"><div class="q-value">{{ quality.days }}</div><div class="q-label">统计周期（天）</div></div></el-col>
      </el-row>

      <el-row :gutter="12">
        <el-col :span="14">
          <div class="chart-title">接入趋势（成功 / 失败）</div>
          <div ref="trendRef" class="quality-chart" />
        </el-col>
        <el-col :span="10">
          <div class="chart-title">失败原因 TOP5</div>
          <div ref="failRef" class="quality-chart" />
          <div v-if="(quality.failReasons || []).length === 0" class="no-fail">近 {{ quality.days }} 天无失败记录 🎉</div>
        </el-col>
      </el-row>
    </el-card>

    <el-card>
      <template #header>
        <div class="card-header">
          <span>数据接入（二级/三级供水公司 → 总公司）</span>
          <div class="actions">
            <el-input v-model="query.companyCode" placeholder="公司编码" clearable style="width: 130px" @keyup.enter="onSearch" />
            <el-select v-model="query.dataType" placeholder="数据类型" clearable style="width: 120px" @change="onSearch">
              <el-option label="抄表" value="meter" />
              <el-option label="账单" value="bill" />
              <el-option label="支付" value="payment" />
              <el-option label="IC卡" value="iccard" />
              <el-option label="公司档案" value="company" />
            </el-select>
            <el-select v-model="query.status" placeholder="状态" clearable style="width: 110px" @change="onSearch">
              <el-option label="待处理" :value="0" />
              <el-option label="处理中" :value="1" />
              <el-option label="成功" :value="2" />
              <el-option label="失败" :value="3" />
            </el-select>
            <el-button type="primary" @click="openDialog">上报数据</el-button>
          </div>
        </div>
      </template>

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="batchNo" label="批次号" />
      <el-table-column prop="companyCode" label="来源公司" />
      <el-table-column label="层级" width="90">
        <template #default="{ row }">
          <el-tag size="small">{{ row.companyLevel === 2 ? '二级' : '三级' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="数据类型" width="120">
        <template #default="{ row }">
          {{ typeText(row.dataType) }}
        </template>
      </el-table-column>
      <el-table-column prop="dataCount" label="条数" width="80" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="failReason" label="失败原因" show-overflow-tooltip />
      <el-table-column prop="createTime" label="接入时间" />
      <el-table-column label="操作" width="80">
        <template #default="{ row }">
          <el-button link type="primary" @click="showDetail(row)">详情</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="query.current"
      v-model:page-size="query.size"
      :total="total"
      :page-sizes="[10, 20, 50, 100]"
      layout="total, sizes, prev, pager, next, jumper"
      @current-change="handlePageChange"
      @size-change="loadData"
      style="margin-top: 16px"
    />
  </el-card>

  <el-dialog v-model="dialogVisible" title="上报数据（走 Kafka 异步接入）" width="520px">
    <el-form :model="form" label-width="90px">
      <el-form-item label="批次号">
        <el-input v-model="form.batchNo" />
      </el-form-item>
      <el-form-item label="来源公司">
        <el-input v-model="form.companyCode" />
      </el-form-item>
      <el-form-item label="层级">
        <el-select v-model="form.companyLevel" style="width: 100%">
          <el-option label="二级" :value="2" />
          <el-option label="三级" :value="3" />
        </el-select>
      </el-form-item>
      <el-form-item label="数据类型">
        <el-select v-model="form.dataType" style="width: 100%">
          <el-option label="抄表" value="meter" />
          <el-option label="账单" value="bill" />
          <el-option label="支付" value="payment" />
          <el-option label="IC卡" value="iccard" />
          <el-option label="公司档案" value="company" />
        </el-select>
      </el-form-item>
      <el-form-item label="数据行">
        <el-input
          v-model="dataRowsText"
          type="textarea"
          :rows="5"
          placeholder='粘贴 JSON 数组，如 meter 类型：[{"customerNo":"CUST-001","customerName":"张三","companyCode":"HQ001","meterNo":"METER-A001","lastRead":0,"currentRead":100}]；留空则仅登记批次'
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" @click="submit">上报</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="detailVisible" title="接入记录详情" width="640px">
    <el-descriptions :column="1" border>
      <el-descriptions-item label="批次号">{{ detailRow?.batchNo || '-' }}</el-descriptions-item>
      <el-descriptions-item label="来源公司">{{ detailRow?.companyCode || '-' }}</el-descriptions-item>
      <el-descriptions-item label="层级">{{ detailRow?.companyLevel === 2 ? '二级' : '三级' }}</el-descriptions-item>
      <el-descriptions-item label="数据类型">{{ typeText(detailRow?.dataType || '') }}</el-descriptions-item>
      <el-descriptions-item label="条数">{{ detailRow?.dataCount ?? '-' }}</el-descriptions-item>
      <el-descriptions-item label="状态">
        <el-tag :type="statusType(detailRow?.status ?? -1)">{{ statusText(detailRow?.status ?? -1) }}</el-tag>
      </el-descriptions-item>
      <el-descriptions-item label="失败原因">{{ detailRow?.failReason || '-' }}</el-descriptions-item>
      <el-descriptions-item label="开始时间">{{ detailRow?.syncStartTime || '-' }}</el-descriptions-item>
      <el-descriptions-item label="结束时间">{{ detailRow?.syncEndTime || '-' }}</el-descriptions-item>
      <el-descriptions-item label="创建时间">{{ detailRow?.createTime || '-' }}</el-descriptions-item>
    </el-descriptions>
  </el-dialog>
</div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import * as echarts from '@/utils/echarts'
import { pageSyncRecord, reportData, accessQuality, type QualityData } from '@/api/dataAccess'
import { pageFieldMappings, createFieldMapping, updateFieldMapping, toggleFieldMapping, type FieldMapping } from '@/api/fieldMapping'
import { queryLineage, type DataLineage } from '@/api/lineage'
import type { DataSyncRecord, DataAccessDTO } from '@/types'

const activeTab = ref('monitor')

/* ---------- 字段映射配置 ---------- */
const mappings = ref<FieldMapping[]>([])
const mappingTotal = ref(0)
const transforms = ['none', 'trim', 'upper', 'lower', 'number']
const mappingQuery = reactive({ current: 1, size: 10, protocol: '', dataType: '' })
async function loadMappings() {
  const res = await pageFieldMappings({ current: mappingQuery.current, size: mappingQuery.size, protocol: mappingQuery.protocol || undefined, dataType: mappingQuery.dataType || undefined })
  if (res.code === 200) { mappings.value = res.data.records; mappingTotal.value = res.data.total }
}
function addMapping() {
  mappings.value.unshift({ protocol: 'http-json', dataType: 'meter', sourceField: '', targetField: '', transform: 'none', enabled: 1 })
}
async function saveMapping(row: FieldMapping) {
  if (!row.sourceField.trim()) { ElMessage.warning('sourceField 不能为空'); return }
  const id = row.id
  if (id !== undefined && id !== null && String(id) !== '') { const res = await updateFieldMapping(id, row); if (res.code === 200) ElMessage.success('已保存') }
  else { const res = await createFieldMapping(row); if (res.code === 200) { row.id = res.data; ElMessage.success('已新增') } }
  loadMappings()
}
async function toggleMapping(row: FieldMapping) {
  if (row.id !== undefined && row.id !== null && String(row.id) !== '') { await toggleFieldMapping(row.id, row.enabled) }
}

/* ---------- 数据血缘 ---------- */
const lineage = ref<DataLineage[]>([])
const lineageQuery = reactive({ batchNo: '', companyCode: '' })
async function loadLineage() {
  const params: any = {}
  if (lineageQuery.batchNo) params.batchNo = lineageQuery.batchNo
  if (lineageQuery.companyCode) params.companyCode = lineageQuery.companyCode
  const res = await queryLineage(params)
  if (res.code === 200) lineage.value = res.data
}
function nodeText(n: number) {
  return ({ 1: '接入受理', 2: '适配解析', 3: '字段映射', 4: '分发/落库' })[n] || '环节' + n
}

const list = ref<DataSyncRecord[]>([])
const total = ref(0)
const loading = ref(false)
const query = reactive({
  current: 1,
  size: 10,
  companyCode: '',
  dataType: undefined as string | undefined,
  status: undefined as number | undefined
})

/* ---------- 接入质量监控 ---------- */
const quality = ref<QualityData>({
  days: 7,
  summary: { total: 0, success: 0, failed: 0, successRate: null },
  trend: [], byCompany: [], failReasons: []
})
const qualityDays = ref(7)
const trendRef = ref<HTMLDivElement>()
const failRef = ref<HTMLDivElement>()
let trendChart: echarts.ECharts | null = null
let failChart: echarts.ECharts | null = null

async function loadQuality() {
  const res = await accessQuality(qualityDays.value)
  if (res.code === 200 && res.data) {
    quality.value = res.data
    await nextTick()
    renderCharts()
  }
}

function renderCharts() {
  if (trendRef.value && !trendChart) trendChart = echarts.init(trendRef.value)
  if (failRef.value && !failChart) failChart = echarts.init(failRef.value)
  const t = quality.value.trend
  if (trendChart) {
    trendChart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { data: ['成功', '失败'], top: 0, right: 8 },
      grid: { left: 8, right: 12, top: 30, bottom: 4, containLabel: true },
      xAxis: { type: 'category', data: t.map(i => i.date.slice(5)), axisLabel: { fontSize: 11 } },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        { name: '成功', type: 'bar', stack: 's', data: t.map(i => i.success), itemStyle: { color: '#67c23a' }, barWidth: 16 },
        { name: '失败', type: 'bar', stack: 's', data: t.map(i => i.failed), itemStyle: { color: '#f56c6c' } }
      ]
    })
  }
  const fr = quality.value.failReasons
  if (failChart) {
    if (fr.length === 0) {
      failChart.clear()
    } else {
      failChart.setOption({
        tooltip: { trigger: 'item' },
        series: [{
          type: 'pie', radius: ['38%', '66%'], center: ['50%', '48%'],
          label: { fontSize: 11, formatter: '{c}次' },
          data: fr.map((r, i) => ({
            name: r.reason.length > 12 ? r.reason.slice(0, 12) + '…' : r.reason,
            value: r.count,
            itemStyle: { color: ['#f56c6c', '#e6a23c', '#ffd166', '#ff9f7a', '#c0c4cc'][i % 5] }
          }))
        }]
      })
    }
  }
}

onMounted(() => {
  loadData()
  loadQuality()
  window.addEventListener('resize', onResize)
})
function onResize() {
  trendChart?.resize()
  failChart?.resize()
}
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  trendChart?.dispose()
  failChart?.dispose()
})

const dialogVisible = ref(false)
const form = reactive<DataAccessDTO>({
  batchNo: '',
  companyCode: '',
  companyLevel: 2,
  dataType: 'meter',
  protocol: 'http-json',
  dataList: []
})
const dataRowsText = ref('')

const detailVisible = ref(false)
const detailRow = ref<DataSyncRecord | null>(null)

function typeText(t: string) {
  const map: Record<string, string> = { meter: '抄表', bill: '账单', payment: '支付', iccard: 'IC卡', company: '公司档案' }
  return map[t] || t
}
function statusText(s: number) {
  return s === 0 ? '待处理' : s === 1 ? '处理中' : s === 2 ? '成功' : '失败'
}
function statusType(s: number) {
  return s === 2 ? 'success' : s === 3 ? 'danger' : 'warning'
}

async function loadData() {
  loading.value = true
  try {
    const params: any = { current: query.current, size: query.size }
    if (query.companyCode) params.companyCode = query.companyCode
    if (query.dataType) params.dataType = query.dataType
    if (query.status !== undefined) params.status = query.status
    const res = await pageSyncRecord(params)
    if (res.code === 200) {
      list.value = res.data.records
      total.value = Number(res.data.total)
    }
  } finally {
    loading.value = false
  }
}
function handlePageChange(page: number) {
  query.current = page
  loadData()
}
function onSearch() {
  query.current = 1
  loadData()
}
function openDialog() {
  Object.assign(form, { batchNo: '', companyCode: '', companyLevel: 2, dataType: 'meter', dataList: [] })
  dataRowsText.value = ''
  dialogVisible.value = true
}
function showDetail(row: DataSyncRecord) {
  detailRow.value = row
  detailVisible.value = true
}
async function submit() {
  const dto: DataAccessDTO = { ...form, dataList: [] }
  if (dataRowsText.value.trim()) {
    try {
      const parsed = JSON.parse(dataRowsText.value)
      if (!Array.isArray(parsed)) throw new Error('not an array')
      dto.dataList = parsed.map((item: any) => (typeof item === 'string' ? item : JSON.stringify(item)))
    } catch {
      ElMessage.error('数据行不是合法 JSON 数组')
      return
    }
  }
  const res = await reportData(dto)
  if (res.code === 200) {
    ElMessage.success(res.data)
    dialogVisible.value = false
    loadData()
    loadQuality()
  }
}
onMounted(loadData)
</script>

<style scoped>
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.dataaccess-container { padding: 0; }
.quality-cards { margin-bottom: 14px; }
.q-card {
  background: #f8fafc;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 12px 0;
  text-align: center;
}
.q-value { font-size: 22px; font-weight: 700; color: #303133; }
.q-unit { font-size: 14px; font-weight: 400; }
.q-label { font-size: 12px; color: #909399; margin-top: 2px; }
.q-card.ok .q-value { color: #67c23a; }
.q-card.bad .q-value { color: #f56c6c; }
.mapping-filter { display: flex; gap: 8px; align-items: center; margin-bottom: 12px; }
.chart-title { font-size: 13px; font-weight: 600; color: #606266; margin-bottom: 6px; }
.quality-chart { width: 100%; height: 260px; }
.no-fail { text-align: center; color: #67c23a; font-size: 13px; padding: 8px 0; }
</style>
