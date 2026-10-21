<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>对账管理</span>
        <div class="actions">
          <el-select v-model="query.status" placeholder="全部结果" clearable style="width: 130px" @change="onSearch">
            <!-- T4 备案：补「待对账 0」筛选项——实体三态 0待对账/1一致/2不一致（ReconcileRecord L20~24），原 select 缺 0 -->
            <el-option label="待对账" :value="0" />
            <el-option label="一致" :value="1" />
            <el-option label="不一致" :value="2" />
          </el-select>
          <!-- T4 备案：写端按钮挂 v-perms（R-W4；码=V11 BUTTON 4831 种子逐字 reconcile:run:execute）；
               run([]) 空数组=后端 autoReconcile 自动对账扫描（ReconcileServiceImpl L47~49 records.isEmpty→autoReconcile），
               形态为后端 List<ReconcileRecord> @RequestBody 逐字兼容 -->
          <el-button v-perms="'reconcile:run:execute'" type="primary" @click="handleRunReconcile">执行对账</el-button>
        </div>
      </div>
    </template>

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="batchNo" label="对账批次" />
      <el-table-column prop="billNo" label="账单号" />
      <el-table-column prop="paymentNo" label="支付单号" />
      <el-table-column prop="customerNo" label="用户编号" />
      <el-table-column prop="companyCode" label="公司" />
      <el-table-column prop="billAmount" label="应付" />
      <el-table-column prop="paidAmount" label="实付" />
      <el-table-column prop="diffAmount" label="差额" />
      <el-table-column label="结果" width="90">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <!-- T4 备案：对账时间接 fmtTime（reconcileTime 为 LocalDateTime 序列化带 T 裸串，ReconcileRecord L54） -->
      <el-table-column label="对账时间" width="170">
        <template #default="{ row }">{{ fmtTime(row.reconcileTime) }}</template>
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
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { pageReconcile, runReconcile as runReconcileApi } from '@/api/reconcile'
import { fmtTime } from '@/utils/format'
import type { ReconcileRecord } from '@/types'

const list = ref<ReconcileRecord[]>([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ current: 1, size: 10, status: undefined as number | undefined })

function statusText(s: number) {
  return s === 1 ? '一致' : s === 2 ? '不一致' : '待对账'
}
function statusType(s: number) {
  return s === 1 ? 'success' : s === 2 ? 'danger' : 'info'
}

async function loadData() {
  loading.value = true
  try {
    const res = await pageReconcile(query)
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
async function handleRunReconcile() {
  const res = await runReconcileApi([])
  if (res.code === 200) {
    ElMessage.success('对账已执行')
    loadData()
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
</style>
