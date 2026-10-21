<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>IC卡管理</span>
        <div>
          <!-- T4 备案：写端按钮挂 v-perms（R-W4；码=V11 BUTTON 4827/4821/4822 种子逐字 iccard:trans:export/card:open/card:recharge） -->
          <el-button v-perms="'iccard:trans:export'" type="warning" @click="handleExportTrans" :loading="exporting">导出流水</el-button>
          <el-button v-perms="'iccard:card:open'" type="primary" @click="openDialog">开卡</el-button>
          <el-button v-perms="'iccard:card:recharge'" type="success" @click="openRecharge">充值</el-button>
        </div>
      </div>
    </template>

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="cardNo" label="卡号" />
      <el-table-column prop="customerNo" label="用户编号" />
      <el-table-column prop="companyCode" label="公司" />
      <el-table-column prop="balance" label="卡内余额" />
      <el-table-column prop="totalRecharge" label="累计充值" />
      <el-table-column label="最近充值时间" width="170">
        <template #default="{ row }">{{ fmtTime(row.lastRechargeTime) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200">
        <template #default="{ row }">
          <!-- T4 备案：挂失/扣费挂 v-perms（码=V11 BUTTON 4824/4823 种子逐字）；扣费限 status=0——
               后端 ensureTradeable 非正常卡拒绝交易（IcCardServiceImpl L130~135，原子更新 eq(status,0) L68/L94） -->
          <el-button v-if="row.status === 0" v-perms="'iccard:card:loss'" size="small" type="warning" @click="handleLoss(row)">挂失</el-button>
          <el-button v-if="row.status === 0" v-perms="'iccard:card:consume'" size="small" @click="openConsume(row)">扣费</el-button>
          <el-button link size="small" type="info" @click="openTrans(row)">流水</el-button>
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

  <el-dialog v-model="openDialogVisible" title="开卡" width="520px">
    <el-form ref="openForm" :model="form" :rules="openRules" label-width="100px">
      <el-form-item label="卡号" prop="cardNo">
        <el-input v-model="form.cardNo" placeholder="请输入卡号" />
      </el-form-item>
      <el-form-item label="用户编号" prop="customerNo">
        <el-input v-model="form.customerNo" placeholder="请输入用户编号" />
      </el-form-item>
      <el-form-item label="公司编码" prop="companyCode">
        <el-input v-model="form.companyCode" placeholder="请输入公司编码" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="openDialogVisible = false">取消</el-button>
      <el-button type="primary" @click="submitOpen">确定</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="rechargeVisible" title="IC卡充值" width="480px">
    <el-form ref="rechargeForm" :model="opForm" :rules="rechargeRules" label-width="100px">
      <el-form-item label="卡号" prop="cardNo">
        <el-input v-model="opForm.cardNo" placeholder="请输入卡号" />
      </el-form-item>
      <el-form-item label="充值金额" prop="amount">
        <el-input-number v-model="opForm.amount" :precision="2" style="width: 100%" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="rechargeVisible = false">取消</el-button>
      <el-button type="primary" @click="submitRecharge">确认充值</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="consumeVisible" title="IC卡扣费" width="480px">
    <el-form ref="consumeForm" :model="opForm" :rules="consumeRules" label-width="100px">
      <el-form-item label="卡号" prop="cardNo">
        <el-input v-model="opForm.cardNo" placeholder="请输入卡号" />
      </el-form-item>
      <el-form-item label="扣费金额" prop="amount">
        <el-input-number v-model="opForm.amount" :precision="2" style="width: 100%" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="consumeVisible = false">取消</el-button>
      <el-button type="primary" @click="submitConsume">确认扣费</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="transVisible" :title="`资金流水 - ${transCardNo}`" width="780px">
    <el-table :data="transList" border stripe v-loading="transLoading">
      <el-table-column label="时间" width="170">
        <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="类型" width="90">
        <template #default="{ row }">
          <el-tag :type="row.transType === 'recharge' ? 'success' : 'warning'">
            {{ row.transType === 'recharge' ? '充值' : '扣费' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="金额" width="110">
        <template #default="{ row }">
          <span :style="{ color: row.transType === 'recharge' ? '#67c23a' : '#f56c6c' }">
            {{ row.transType === 'recharge' ? '+' : '-' }}{{ row.amount }}
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="balanceBefore" label="变动前" />
      <el-table-column prop="balanceAfter" label="变动后" />
      <el-table-column prop="operatorName" label="操作人" width="100" />
      <el-table-column prop="remark" label="备注" show-overflow-tooltip />
    </el-table>

    <el-pagination
      v-model:current-page="transQuery.current"
      v-model:page-size="transQuery.size"
      :total="transTotal"
      layout="total, prev, pager, next"
      @current-change="loadTrans"
      style="margin-top: 16px"
    />
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { pageIcCard, openCard, rechargeCard, consumeCard, reportLoss, pageCardTrans, exportCardTransExcel } from '@/api/iccard'
import { fmtTime } from '@/utils/format'
import type { IcCard, IcCardTrans } from '@/types'

const list = ref<IcCard[]>([])
const total = ref(0)
const loading = ref(false)
const exporting = ref(false)
const query = reactive({ current: 1, size: 10 })

const openDialogVisible = ref(false)
const rechargeVisible = ref(false)
const consumeVisible = ref(false)
const openForm = ref<FormInstance>()
const rechargeForm = ref<FormInstance>()
const consumeForm = ref<FormInstance>()
const form = reactive<IcCard>({ cardNo: '', customerNo: '', companyCode: '' })
const opForm = reactive({ cardNo: '', amount: 0 })

const transVisible = ref(false)
const transLoading = ref(false)
const transCardNo = ref('')
const transList = ref<IcCardTrans[]>([])
const transTotal = ref(0)
const transQuery = reactive({ current: 1, size: 10 })

const openRules: FormRules = {
  cardNo: [{ required: true, message: '卡号不能为空', trigger: 'blur' }],
  customerNo: [{ required: true, message: '用户编号不能为空', trigger: 'blur' }],
  companyCode: [{ required: true, message: '公司编码不能为空', trigger: 'blur' }]
}
const rechargeRules: FormRules = {
  cardNo: [{ required: true, message: '卡号不能为空', trigger: 'blur' }],
  amount: [{ required: true, message: '充值金额不能为空', trigger: 'blur' }]
}
const consumeRules: FormRules = {
  cardNo: [{ required: true, message: '卡号不能为空', trigger: 'blur' }],
  amount: [{ required: true, message: '扣费金额不能为空', trigger: 'blur' }]
}

function statusText(s: number) {
  return s === 1 ? '已挂失' : s === 2 ? '已注销' : '正常'
}
function statusType(s: number) {
  return s === 1 ? 'warning' : s === 2 ? 'info' : 'success'
}

async function loadData() {
  loading.value = true
  try {
    const res = await pageIcCard(query)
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
function openDialog() {
  Object.assign(form, { cardNo: '', customerNo: '', companyCode: '' })
  openDialogVisible.value = true
}
async function submitOpen() {
  if (!openForm.value) return
  await openForm.value.validate(async (valid) => {
    if (!valid) return
    const res = await openCard(form)
    if (res.code === 200) {
      ElMessage.success('开卡成功')
      openDialogVisible.value = false
      loadData()
    }
  })
}
function openRecharge() {
  Object.assign(opForm, { cardNo: '', amount: 0 })
  rechargeVisible.value = true
}
async function submitRecharge() {
  if (!rechargeForm.value) return
  await rechargeForm.value.validate(async (valid) => {
    if (!valid) return
    const res = await rechargeCard(opForm.cardNo, opForm.amount)
    if (res.code === 200) {
      ElMessage.success('充值成功')
      rechargeVisible.value = false
      loadData()
    }
  })
}
function openConsume(row: IcCard) {
  Object.assign(opForm, { cardNo: row.cardNo, amount: 0 })
  consumeVisible.value = true
}
async function submitConsume() {
  if (!consumeForm.value) return
  await consumeForm.value.validate(async (valid) => {
    if (!valid) return
    const res = await consumeCard(opForm.cardNo, opForm.amount)
    if (res.code === 200) {
      ElMessage.success('扣费成功')
      consumeVisible.value = false
      loadData()
    }
  })
}
async function handleLoss(card: IcCard) {
  try {
    await ElMessageBox.confirm(`确定将卡 ${card.cardNo} 设为挂失?`, '提示', { type: 'warning' })
    const res = await reportLoss(card.cardNo)
    if (res.code === 200) {
      ElMessage.success('挂失成功')
      loadData()
    }
  } catch (e) {
    // 用户取消确认
  }
}

function openTrans(row: IcCard) {
  transCardNo.value = row.cardNo
  transQuery.current = 1
  transVisible.value = true
  loadTrans()
}

async function loadTrans() {
  transLoading.value = true
  try {
    const res = await pageCardTrans({ current: transQuery.current, size: transQuery.size, cardNo: transCardNo.value })
    if (res.code === 200) {
      transList.value = res.data.records
      // T4 备案：total Number() 兜底（后端 PageResult total 为 Long，对齐五页分页口径）
      transTotal.value = Number(res.data.total)
    }
  } finally {
    transLoading.value = false
  }
}
async function handleExportTrans() {
  exporting.value = true
  try {
    await exportCardTransExcel()
  } finally {
    exporting.value = false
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
</style>
