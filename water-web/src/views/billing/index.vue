<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>账单管理</span>
        <div class="actions">
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px" @change="onSearch">
            <el-option label="未缴" :value="0" />
            <el-option label="已缴" :value="1" />
            <el-option label="逾期" :value="2" />
            <el-option label="作废" :value="3" />
          </el-select>
          <el-button type="warning" @click="handleExport" :loading="exporting">导出 Excel</el-button>
          <el-button type="primary" @click="openDialog">生成账单</el-button>
        </div>
      </div>
    </template>

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="billNo" label="账单号" />
      <el-table-column prop="customerNo" label="用户编号" />
      <el-table-column prop="customerName" label="用户名" />
      <el-table-column prop="companyCode" label="公司" />
      <el-table-column prop="usageAmount" label="用水量" />
      <el-table-column prop="waterFee" label="水费" />
      <el-table-column prop="sewageFee" label="污水费" />
      <el-table-column prop="totalAmount" label="应收" />
      <el-table-column prop="paidAmount" label="已收" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.status === 0" link type="primary" @click="handleSettle(row)">核销</el-button>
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

  <el-dialog v-model="dialogVisible" title="生成账单" width="520px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="账单号" prop="billNo"><el-input v-model="form.billNo" placeholder="可留空自动生成" /></el-form-item>
      <el-form-item label="用户编号" prop="customerNo"><el-input v-model="form.customerNo" placeholder="如 CUST-001" /></el-form-item>
      <el-form-item label="用户名" prop="customerName"><el-input v-model="form.customerName" placeholder="如 张三" /></el-form-item>
      <el-form-item label="公司编码" prop="companyCode"><el-input v-model="form.companyCode" placeholder="如 HQ001" /></el-form-item>
      <el-form-item label="用水量" prop="usageAmount"><el-input-number v-model="form.usageAmount" :precision="2" :min="0" /></el-form-item>
      <el-form-item label="水费" prop="waterFee"><el-input-number v-model="form.waterFee" :precision="2" :min="0" /></el-form-item>
      <el-form-item label="污水费" prop="sewageFee"><el-input-number v-model="form.sewageFee" :precision="2" :min="0" /></el-form-item>
      <el-form-item label="附加费" prop="extraFee"><el-input-number v-model="form.extraFee" :precision="2" :min="0" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" @click="submit">生成</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted, onUnmounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { pageBilling, generateBill, settleBill, exportBillingExcel } from '@/api/billing'
import type { Bill } from '@/types'
import { createLatestRequest } from '@/utils/latestRequest'

const list = ref<Bill[]>([])
const total = ref(0)
const loading = ref(false)
const exporting = ref(false)
const query = reactive({ current: 1, size: 10, status: undefined as number | undefined })

const dialogVisible = ref(false)
const formRef = ref()
const formRules = {
  customerNo: [{ required: true, message: '用户编号不能为空', trigger: 'blur' }],
  customerName: [{ required: true, message: '用户名不能为空', trigger: 'blur' }],
  companyCode: [{ required: true, message: '公司编码不能为空', trigger: 'blur' }],
  waterFee: [{ required: true, message: '水费不能为空', trigger: 'blur' }]
}
const form = reactive<Bill>({
  billNo: '',
  customerNo: '',
  customerName: '',
  companyCode: '',
  usageAmount: 0,
  waterFee: 0,
  sewageFee: 0,
  extraFee: 0
})

function statusText(s: number) {
  return s === 1 ? '已缴' : s === 2 ? '逾期' : s === 3 ? '作废' : '未缴'
}
function statusType(s: number) {
  return s === 1 ? 'success' : s === 2 ? 'danger' : s === 3 ? 'info' : 'warning'
}

const listRequest = createLatestRequest()

async function loadData() {
  const params = { ...query }
  try {
    await listRequest.run(() => pageBilling(params), {
      onStart: () => { loading.value = true },
      onSuccess: (res) => {
        if (res.code === 200) {
          list.value = res.data.records
          total.value = Number(res.data.total)
        }
      },
      onFinally: () => { loading.value = false }
    })
  } catch {
    // 请求失败已由统一拦截器提示，保留当前列表。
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
/** 账单核销 */
async function handleSettle(row: Bill) {
  let value: string
  try {
    const { value: v } = await ElMessageBox.prompt('请输入实收金额(元)', '账单核销 ' + row.billNo, {
      inputValue: String(row.totalAmount ?? ''),
      inputPattern: /^\d+(\.\d{1,2})?$/,
      inputErrorMessage: '请输入有效金额'
    })
    value = v
  } catch {
    return // 用户取消
  }
  const res = await settleBill(row.billNo, Number(value))
  if (res.code === 200) {
    ElMessage.success('核销成功')
    loadData()
  }
}
function openDialog() {
  Object.assign(form, { billNo: '', customerNo: '', customerName: '', companyCode: '', usageAmount: 0, waterFee: 0, sewageFee: 0, extraFee: 0 })
  dialogVisible.value = true
}
async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    const res = await generateBill(form)
    if (res.code === 200) {
      ElMessage.success('账单生成成功')
      dialogVisible.value = false
      loadData()
    }
  })
}
async function handleExport() {
  exporting.value = true
  try {
    await exportBillingExcel(query.status)
  } finally {
    exporting.value = false
  }
}
onMounted(loadData)
onUnmounted(listRequest.dispose)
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
