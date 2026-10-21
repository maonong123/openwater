<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>支付管理</span>
        <div class="actions">
          <el-select v-model="query.payStatus" placeholder="全部状态" clearable style="width: 130px" @change="onSearch">
            <el-option label="已创建" :value="0" />
            <el-option label="支付中" :value="1" />
            <el-option label="成功" :value="2" />
            <el-option label="失败" :value="3" />
            <el-option label="已退款" :value="4" />
          </el-select>
          <!-- T4 备案：写端按钮挂 v-perms（R-W4；码=V11 BUTTON 4811 种子逐字 payment:pay:create） -->
          <el-button v-perms="'payment:pay:create'" type="primary" @click="openDialog">创建支付</el-button>
        </div>
      </div>
    </template>

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="paymentNo" label="支付单号" />
      <el-table-column prop="billNo" label="账单号" />
      <el-table-column prop="customerNo" label="用户编号" />
      <el-table-column prop="companyCode" label="公司" />
      <el-table-column prop="payAmount" label="支付金额" />
      <el-table-column label="支付方式" width="110">
        <template #default="{ row }">{{ channelText(row.payChannel) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusType(row.payStatus)">{{ statusText(row.payStatus) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="支付时间" width="170">
        <template #default="{ row }">{{ fmtTime(row.payTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="160">
        <template #default="{ row }">
          <!-- T4 备案：按钮级权限收编 v-perms（码=V11 BUTTON 4812/4813 种子逐字），替代旧 v-if 角色门
               canManagePayment(['admin','paymanager'])——OpenWater 权限事实源=@ss.hasPermi + 种子 role_menu，
               角色码 paymanager 在 openwater-server 种子零对应（旧 V2 遗留）；
               回调状态放宽 0→0/1（后端原子抢占 in(pay_status,0,1)，PaymentServiceImpl L98） -->
          <el-button v-if="row.payStatus === 0 || row.payStatus === 1" v-perms="'payment:pay:success'" size="small" type="success" @click="handleSuccess(row)">支付成功</el-button>
          <el-button v-if="row.payStatus === 2" v-perms="'payment:pay:refund'" size="small" type="warning" @click="handleRefund(row)">退款</el-button>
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

  <el-dialog v-model="dialogVisible" title="创建支付单" width="520px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="账单号" prop="billNo"><el-input v-model="form.billNo" placeholder="如 BILL-2024-001" /></el-form-item>
      <el-form-item label="用户编号" prop="customerNo"><el-input v-model="form.customerNo" placeholder="如 CUST-001" /></el-form-item>
      <el-form-item label="公司编码" prop="companyCode"><el-input v-model="form.companyCode" placeholder="如 HQ001" /></el-form-item>
      <el-form-item label="支付金额" prop="payAmount"><el-input-number v-model="form.payAmount" :precision="2" :min="0.01" /></el-form-item>
      <el-form-item label="支付方式" prop="payChannel">
        <el-select v-model="form.payChannel" style="width: 100%">
          <el-option label="微信" value="wechat" />
          <el-option label="支付宝" value="alipay" />
          <el-option label="银行代扣" value="bank" />
          <el-option label="IC卡" value="ic" />
          <el-option label="柜台" value="counter" />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" @click="submit">创建</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { pagePayment, createPayment, paySuccess, refundPayment } from '@/api/payment'
import { fmtTime } from '@/utils/format'
import type { PaymentOrder } from '@/types'

// T4 备案：canManagePayment 角色门移除（旧 water-web 遗留 hasRole(['admin','paymanager'])，
// paymanager 角色在 OpenWater 种子零对应）——写端按钮改挂 v-perms（perms 为后端 @PreAuthorize 同源事实源）

const list = ref<PaymentOrder[]>([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ current: 1, size: 10, payStatus: undefined as number | undefined })

const dialogVisible = ref(false)
const formRef = ref<FormInstance>()
const formRules: FormRules = {
  billNo: [{ required: true, message: '账单号不能为空', trigger: 'blur' }],
  customerNo: [{ required: true, message: '用户编号不能为空', trigger: 'blur' }],
  companyCode: [{ required: true, message: '公司编码不能为空', trigger: 'blur' }],
  payAmount: [{ required: true, validator: (rule: any, value: any, callback: any) => {
    if (value === null || value === undefined || value <= 0) {
      callback(new Error('支付金额必须大于 0'))
    } else {
      callback()
    }
  }, trigger: 'blur' }],
  payChannel: [{ required: true, message: '请选择支付方式', trigger: 'change' }]
}
const form = reactive<PaymentOrder>({
  billNo: '',
  customerNo: '',
  companyCode: '',
  payAmount: 0,
  payChannel: 'wechat'
})

function channelText(c: string) {
  const map: Record<string, string> = { wechat: '微信', alipay: '支付宝', bank: '银行代扣', ic: 'IC卡', counter: '柜台' }
  return map[c] || c
}
function statusText(s: number) {
  return s === 2 ? '成功' : s === 3 ? '失败' : s === 4 ? '已退款' : s === 1 ? '支付中' : '已创建'
}
function statusType(s: number) {
  return s === 2 ? 'success' : s === 3 ? 'danger' : s === 4 ? 'info' : 'warning'
}

async function loadData() {
  loading.value = true
  try {
    const res = await pagePayment(query)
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
  Object.assign(form, { billNo: '', customerNo: '', companyCode: '', payAmount: 0, payChannel: 'wechat' })
  dialogVisible.value = true
}
async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    const res = await createPayment(form)
    if (res.code === 200) {
      ElMessage.success('支付单已创建')
      dialogVisible.value = false
      loadData()
    }
  })
}
async function handleSuccess(row: PaymentOrder) {
  let value = ''
  try {
    const r = await ElMessageBox.prompt('请输入第三方交易号', '支付成功回调', {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      inputPattern: /^.+$/,
      inputErrorMessage: '交易号不能为空'
    })
    value = r.value
  } catch {
    return // 用户取消
  }
  if (!value) return
  try {
    const res = await paySuccess(row.paymentNo!, value)
    if (res.code === 200) {
      ElMessage.success('回调成功')
      loadData()
    }
  } catch (e: any) {
    // 接口失败必须提示（不能静默吞掉）
    ElMessage.error(e?.message || '支付回调失败')
  }
}
async function handleRefund(row: PaymentOrder) {
  // T5（T4 评审 P2-2）：confirm 包 try/catch 对齐 iccard handleLoss/billing 规范款——
  // 用户取消时 ElMessageBox.confirm 以 reject 落 unhandled rejection（控制台报错）
  try {
    await ElMessageBox.confirm('确认退款？', '提示', { type: 'warning' })
  } catch {
    return // 用户取消
  }
  const res = await refundPayment(row.paymentNo!, row.payAmount)
  if (res.code === 200) {
    ElMessage.success('退款处理成功')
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
