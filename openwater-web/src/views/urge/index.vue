<template>
  <div class="urge-container">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>
            欠费催缴
            <span class="header-tip">出账满 {{ config.overdueDays }} 天未缴清进入催缴；违约金 = 欠费本金 × {{ rateText }} × 逾期天数，封顶不超本金</span>
          </span>
          <!-- T4 备案：导出按钮挂 v-perms（R-W4；码=V9 BUTTON 4722 种子逐字 billing:urge:export，与 @PreAuthorize 逐字一致） -->
          <el-button v-perms="'billing:urge:export'" type="warning" :loading="exporting" @click="handleExport">导出催缴单</el-button>
        </div>
      </template>

      <!-- 汇总卡 -->
      <el-row :gutter="12" class="summary-row">
        <el-col :span="6">
          <div class="summary-card">
            <div class="summary-value">{{ summary.count }}</div>
            <div class="summary-label">逾期账单数</div>
          </div>
        </el-col>
        <el-col :span="6">
          <div class="summary-card">
            <div class="summary-value">{{ fmtMoney(summary.totalUnpaid) }}</div>
            <div class="summary-label">欠费本金（元）</div>
          </div>
        </el-col>
        <el-col :span="6">
          <div class="summary-card warn">
            <div class="summary-value">{{ fmtMoney(summary.totalLateFee) }}</div>
            <div class="summary-label">违约金合计（元）</div>
          </div>
        </el-col>
        <el-col :span="6">
          <div class="summary-card danger">
            <div class="summary-value">{{ fmtMoney(summary.totalDue) }}</div>
            <div class="summary-label">应缴合计（元）</div>
          </div>
        </el-col>
      </el-row>

      <el-form :model="query" inline class="filter-form" @submit.prevent="onSearch">
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="账单号 / 户号 / 户名" clearable style="width: 200px" @keyup.enter="onSearch" />
        </el-form-item>
        <el-form-item label="公司">
          <el-input v-model="query.companyCode" placeholder="公司编码" clearable style="width: 130px" @keyup.enter="onSearch" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="onSearch">查询</el-button>
        </el-form-item>
      </el-form>

      <el-table :data="list" stripe v-loading="loading" border>
        <el-table-column prop="customerNo" label="户号" width="110" />
        <el-table-column prop="customerName" label="户名" width="100" />
        <el-table-column prop="address" label="用水地址" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">{{ row.address || '-' }}</template>
        </el-table-column>
        <el-table-column prop="billNo" label="账单号" width="170" />
        <el-table-column label="出账日期" width="110" align="center">
          <template #default="{ row }">{{ (row.generateTime || '').slice(0, 10) }}</template>
        </el-table-column>
        <el-table-column label="逾期天数" width="90" align="center">
          <template #default="{ row }">
            <span :class="row.overdueDays > 60 ? 'overdue-bad' : ''">{{ row.overdueDays }} 天</span>
          </template>
        </el-table-column>
        <el-table-column label="欠费本金" width="100" align="right">
          <template #default="{ row }">{{ fmtMoney(row.unpaidAmount) }}</template>
        </el-table-column>
        <el-table-column label="违约金" width="100" align="right">
          <template #default="{ row }">{{ fmtMoney(row.lateFee) }}</template>
        </el-table-column>
        <el-table-column label="应缴合计" width="110" align="right">
          <template #default="{ row }">
            <span class="total-due">{{ fmtMoney(row.totalDue) }}</span>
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
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, computed, onMounted } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { pageUrge, exportUrgeExcel, type UrgeRow } from '@/api/urge'
import { fmtMoney } from '@/utils/format'

const query = reactive({ current: 1, size: 10, keyword: '', companyCode: '' })
const list = ref<UrgeRow[]>([])
const total = ref(0)
const loading = ref(false)
const exporting = ref(false)
const summary = ref<{ count: number; totalUnpaid: number; totalLateFee: number; totalDue: number }>({
  count: 0, totalUnpaid: 0, totalLateFee: 0, totalDue: 0
})
const config = ref<{ overdueDays: number; lateFeeDailyRate: number; payDeadlineDays: number }>({
  overdueDays: 30, lateFeeDailyRate: 0.001, payDeadlineDays: 15
})

const rateText = computed(() => {
  const r = Number(config.value.lateFeeDailyRate)
  if (!r) return '0'
  // 0.001 -> 日千分之一；0.0005 -> 日万分之五
  const perDay = r * 10000
  return perDay >= 1 ? `日千分之${perDay / 10}` : `日万分之${perDay}`
})

async function loadData() {
  loading.value = true
  try {
    const params: any = { current: query.current, size: query.size }
    if (query.keyword) params.keyword = query.keyword
    if (query.companyCode) params.companyCode = query.companyCode
    const res = await pageUrge(params)
    if (res.code === 200 && res.data) {
      list.value = res.data.records || []
      total.value = Number(res.data.total) || 0
      summary.value = res.data.summary || summary.value
      if (res.data.config) config.value = res.data.config
    }
  } finally {
    loading.value = false
  }
}

async function handleExport() {
  exporting.value = true
  try {
    await exportUrgeExcel({ keyword: query.keyword || undefined, companyCode: query.companyCode || undefined })
  } finally {
    exporting.value = false
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

onMounted(loadData)
</script>

<style scoped>
.urge-container { padding: 16px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.header-tip { font-size: 12px; color: #c0c4cc; margin-left: 8px; }
.filter-form { margin-bottom: 4px; }
.summary-row { margin-bottom: 16px; }
.summary-card {
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  border-top: 3px solid #409eff;
  padding: 14px 0;
  text-align: center;
}
.summary-card.warn { border-top-color: #e6a23c; }
.summary-card.danger { border-top-color: #f56c6c; }
.summary-value { font-size: 22px; font-weight: 700; color: #303133; }
.summary-label { font-size: 13px; color: #909399; margin-top: 4px; }
.overdue-bad { color: #f56c6c; font-weight: 600; }
.total-due { color: #f56c6c; font-weight: 600; }
</style>
