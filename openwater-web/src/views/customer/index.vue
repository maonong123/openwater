<template>
  <div class="customer-container">
    <el-tabs v-model="pageTab" class="customer-tabs">
      <!-- Tab 1: 客户档案 -->
      <el-tab-pane label="客户档案" name="list">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>客户档案</span>
          <el-button type="primary" :icon="Plus" @click="openAdd">新增客户</el-button>
        </div>
      </template>

      <el-form :model="query" inline class="filter-form" @submit.prevent="onSearch">
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="编号 / 户名 / 电话" clearable style="width: 200px" @keyup.enter="onSearch" />
        </el-form-item>
        <el-form-item label="公司">
          <el-input v-model="query.companyCode" placeholder="公司编码" clearable style="width: 130px" @keyup.enter="onSearch" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 110px" @change="onSearch">
            <el-option label="正常" :value="0" />
            <el-option label="暂停" :value="1" />
            <el-option label="销户" :value="2" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="onSearch">查询</el-button>
        </el-form-item>
      </el-form>

      <el-table :data="list" stripe v-loading="loading" border>
        <el-table-column prop="customerNo" label="客户编号" width="112" />
        <el-table-column prop="customerName" label="户名" width="100" />
        <el-table-column label="类型" width="70" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.customerType === 2 ? 'warning' : 'success'" effect="plain">
              {{ row.customerType === 2 ? '单位' : '居民' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="phone" label="电话" width="112" />
        <el-table-column prop="address" label="用水地址" min-width="120" show-overflow-tooltip />
        <el-table-column prop="companyCode" label="公司" width="80" align="center" />
        <el-table-column label="用水性质" width="90" align="center">
          <template #default="{ row }">{{ waterUseText(row.waterUseType) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 0 ? 'success' : row.status === 1 ? 'warning' : 'info'" size="small">
              {{ statusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="178" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="openProfile(row)">360视图</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-dropdown style="margin-left: 6px; vertical-align: middle" @command="(cmd: string) => onRowCommand(cmd, row)">
              <el-button link type="primary">更多<el-icon><ArrowDown /></el-icon></el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="apply">变更申请</el-dropdown-item>
                  <el-dropdown-item v-if="row.status !== 2" command="close" divided>销户</el-dropdown-item>
                  <el-dropdown-item command="delete">删除</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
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
      </el-tab-pane>

      <!-- Tab 2: 变更审批（过户/销户） -->
      <el-tab-pane label="变更审批" name="apply">
        <el-card>
          <template #header>
            <div class="card-header">
              <span>档案变更申请（过户 / 销户）</span>
              <el-tag size="small" type="info">待审核 {{ applyPending }} 条</el-tag>
            </div>
          </template>

          <el-form :model="applyQuery" inline class="filter-form" @submit.prevent="() => { applyQuery.current = 1; loadApplies() }">
            <el-form-item label="状态">
              <el-select v-model="applyQuery.status" placeholder="全部" clearable style="width: 120px" @change="() => { applyQuery.current = 1; loadApplies() }">
                <el-option label="待审核" :value="0" />
                <el-option label="已通过" :value="1" />
                <el-option label="已驳回" :value="2" />
              </el-select>
            </el-form-item>
            <el-form-item label="类型">
              <el-select v-model="applyQuery.applyType" placeholder="全部" clearable style="width: 120px" @change="() => { applyQuery.current = 1; loadApplies() }">
                <el-option label="过户" :value="1" />
                <el-option label="销户" :value="2" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :icon="Search" @click="() => { applyQuery.current = 1; loadApplies() }">查询</el-button>
            </el-form-item>
          </el-form>

          <el-table :data="applyList" stripe v-loading="applyLoading" border>
            <el-table-column prop="applyNo" label="申请单号" width="160" />
            <el-table-column prop="customerNo" label="客户编号" width="110" />
            <el-table-column label="类型" width="80" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="row.applyType === 1 ? 'primary' : 'danger'" effect="plain">
                  {{ row.applyType === 1 ? '过户' : '销户' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="oldOwner" label="原户名" width="100" />
            <el-table-column label="新户名" width="100">
              <template #default="{ row }">{{ row.newOwner || '-' }}</template>
            </el-table-column>
            <el-table-column prop="reason" label="申请原因" min-width="150" show-overflow-tooltip />
            <el-table-column label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="row.status === 0 ? 'warning' : row.status === 1 ? 'success' : 'info'" size="small">
                  {{ applyStatusText(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="applicant" label="申请人" width="90" />
            <el-table-column label="审核" min-width="140">
              <template #default="{ row }">
                <span v-if="row.status === 0">-</span>
                <span v-else class="apply-audit">{{ row.auditor }}：{{ row.auditRemark || '-' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right" align="center">
              <template #default="{ row }">
                <el-button v-if="row.status === 0 && isAdmin" link type="primary" @click="openAudit(row)">审核</el-button>
                <span v-else>-</span>
              </template>
            </el-table-column>
          </el-table>

          <el-pagination
            v-model:current-page="applyQuery.current"
            v-model:page-size="applyQuery.size"
            :total="applyTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadApplies"
            @size-change="loadApplies"
            style="margin-top: 16px"
          />
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="editVisible" :title="form.id ? '编辑客户' : '新增客户'" width="540px">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
        <el-form-item label="客户编号" prop="customerNo">
          <el-input v-model="form.customerNo" placeholder="如 CUST-101" :disabled="!!form.id" />
        </el-form-item>
        <el-form-item label="户名" prop="customerName">
          <el-input v-model="form.customerName" placeholder="客户名称" />
        </el-form-item>
        <el-form-item label="客户类型">
          <el-radio-group v-model="form.customerType">
            <el-radio :value="1">居民</el-radio>
            <el-radio :value="2">单位</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="用水性质">
          <el-select v-model="form.waterUseType" style="width: 100%">
            <el-option label="居民生活" :value="1" />
            <el-option label="非居民" :value="2" />
            <el-option label="特种用水" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="联系电话">
          <el-input v-model="form.phone" placeholder="11 位手机号" maxlength="11" />
        </el-form-item>
        <el-form-item label="用水地址">
          <el-input v-model="form.address" placeholder="详细地址" />
        </el-form-item>
        <el-form-item label="所属公司">
          <el-input v-model="form.companyCode" placeholder="如 HQ001" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 变更申请弹窗 -->
    <el-dialog v-model="applyVisible" title="档案变更申请" width="500px">
      <el-alert :title="`${applyForm.customerNo}（${applyForm.oldOwner}）`" type="info" :closable="false" style="margin-bottom: 14px" />
      <el-form ref="applyFormRef" :model="applyForm" :rules="applyRules" label-width="80px">
        <el-form-item label="类型">
          <el-radio-group v-model="applyForm.applyType">
            <el-radio :value="1">过户</el-radio>
            <el-radio :value="2">销户</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="applyForm.applyType === 1" label="新户名" prop="newOwner">
          <el-input v-model="applyForm.newOwner" placeholder="过户后户名" />
        </el-form-item>
        <el-form-item v-if="applyForm.applyType === 1" label="新电话">
          <el-input v-model="applyForm.newPhone" placeholder="新业主联系电话（可空）" maxlength="11" />
        </el-form-item>
        <el-form-item label="申请原因" prop="reason">
          <el-input v-model="applyForm.reason" type="textarea" :rows="2" placeholder="如：房屋出售 / 拆迁注销" />
        </el-form-item>
      </el-form>
      <div class="apply-tip">提交后进入待审核状态，审核通过自动执行变更。</div>
      <template #footer>
        <el-button @click="applyVisible = false">取消</el-button>
        <el-button type="primary" :loading="applying" @click="submitApply">提交申请</el-button>
      </template>
    </el-dialog>

    <!-- 审核弹窗 -->
    <el-dialog v-model="auditVisible" title="变更申请审核" width="480px">
      <el-descriptions :column="2" border size="small" style="margin-bottom: 14px">
        <el-descriptions-item label="单号">{{ auditRow?.applyNo }}</el-descriptions-item>
        <el-descriptions-item label="类型">{{ auditRow?.applyType === 1 ? '过户' : '销户' }}</el-descriptions-item>
        <el-descriptions-item label="客户">{{ auditRow?.customerNo }}（{{ auditRow?.oldOwner }}）</el-descriptions-item>
        <el-descriptions-item label="新户名">{{ auditRow?.newOwner || '-' }}</el-descriptions-item>
        <el-descriptions-item label="原因" :span="2">{{ auditRow?.reason || '-' }}</el-descriptions-item>
      </el-descriptions>
      <el-form label-width="80px">
        <el-form-item label="审核意见">
          <el-input v-model="auditRemark" type="textarea" :rows="2" placeholder="审核意见（可空）" />
        </el-form-item>
      </el-form>
      <div class="apply-tip">通过后将自动执行变更：过户更新户名/电话；销户将客户置为「销户」状态。</div>
      <template #footer>
        <el-button type="danger" :loading="auditing" @click="submitAudit(false)">驳 回</el-button>
        <el-button type="primary" :loading="auditing" @click="submitAudit(true)">通过并执行</el-button>
      </template>
    </el-dialog>

    <!-- 360 视图抽屉 -->
    <el-drawer v-model="profileVisible" :title="`客户360视图 - ${profileData.customer?.customerName || ''}`" size="62%">
      <el-descriptions :column="2" border size="small" style="margin-bottom: 16px">
        <el-descriptions-item label="客户编号">{{ profileData.customer?.customerNo }}</el-descriptions-item>
        <el-descriptions-item label="户名">{{ profileData.customer?.customerName }}</el-descriptions-item>
        <el-descriptions-item label="电话">{{ profileData.customer?.phone || '-' }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag size="small" :type="(profileData.customer?.status ?? 0) === 0 ? 'success' : 'info'">
            {{ statusText(profileData.customer?.status ?? 0) }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="用水地址" :span="2">{{ profileData.customer?.address || '-' }}</el-descriptions-item>
      </el-descriptions>

      <el-tabs v-model="activeTab">
        <el-tab-pane label="抄表记录" name="meter">
          <el-table :data="profileData.meterReads || []" size="small" border max-height="320">
            <el-table-column prop="meterNo" label="表号" width="120" />
            <el-table-column prop="lastRead" label="上次读数" width="100" align="right" />
            <el-table-column prop="currentRead" label="本次读数" width="100" align="right" />
            <el-table-column prop="usageAmount" label="用量" width="90" align="right" />
            <el-table-column label="时间" width="160">
              <template #default="{ row }">{{ fmtTime(row.readTime || row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="状态" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 2 ? 'danger' : 'success'">
                  {{ row.status === 2 ? '异常' : '正常' }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="账单" name="bill">
          <el-table :data="profileData.bills || []" size="small" border max-height="320">
            <el-table-column prop="billNo" label="账单号" width="170" />
            <el-table-column prop="totalAmount" label="应收" width="90" align="right" />
            <el-table-column prop="paidAmount" label="已缴" width="90" align="right" />
            <el-table-column label="状态" width="80" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 1 ? 'success' : row.status === 2 ? 'danger' : 'warning'">
                  {{ billStatusText(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="出账时间">
              <template #default="{ row }">{{ fmtTime(row.generateTime) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="缴费记录" name="pay">
          <el-table :data="profileData.payments || []" size="small" border max-height="320">
            <el-table-column prop="paymentNo" label="支付单号" width="190" />
            <el-table-column prop="payAmount" label="金额" width="100" align="right" />
            <el-table-column prop="payChannel" label="渠道" width="90" align="center" />
            <el-table-column label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="row.payStatus === 2 ? 'success' : row.payStatus === 4 ? 'info' : 'warning'">
                  {{ payStatusText(row.payStatus) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="支付时间">
              <template #default="{ row }">{{ fmtTime(row.payTime || row.createTime) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="IC卡" name="ic">
          <el-table :data="profileData.icCards || []" size="small" border max-height="150">
            <el-table-column prop="cardNo" label="卡号" />
            <el-table-column prop="balance" label="余额" width="100" align="right" />
            <el-table-column prop="totalRecharge" label="累计充值" width="110" align="right" />
            <el-table-column label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 0 ? 'success' : 'warning'">
                  {{ row.status === 0 ? '正常' : '已挂失' }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
          <el-table :data="profileData.icTrans || []" size="small" border max-height="220" style="margin-top: 8px">
            <el-table-column prop="cardNo" label="卡号" width="140" />
            <el-table-column label="类型" width="80" align="center">
              <template #default="{ row }">
                <span :style="{ color: row.transType === 'recharge' ? '#67c23a' : '#f56c6c' }">
                  {{ row.transType === 'recharge' ? '充值' : '扣费' }}
                </span>
              </template>
            </el-table-column>
            <el-table-column prop="amount" label="金额" width="90" align="right" />
            <el-table-column prop="balanceAfter" label="变动后余额" width="110" align="right" />
            <el-table-column label="时间">
              <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, computed, onMounted, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Plus, ArrowDown } from '@element-plus/icons-vue'
import { pageCustomers, saveCustomer, updateCustomer, updateCustomerStatus, deleteCustomer, customerProfile, pageCustomerApplies, createCustomerApply, auditCustomerApply, type Customer } from '@/api/customer'
import { fmtTime } from '@/utils/format'
import { useUserStore } from '@/store/user'

const userStore = useUserStore()
// T1-R：quality 评审整改——profile 返回 roles[]（无 roleKey 单值字段），admin 判定改读 roles[]（与 MainLayout isAdmin 同口径）
const isAdmin = computed(() => (userStore.userInfo?.roles || []).includes('admin'))
const pageTab = ref('list')

const query = reactive({ current: 1, size: 10, keyword: '', companyCode: '', status: undefined as number | undefined })
const list = ref<Customer[]>([])
const total = ref(0)
const loading = ref(false)

const editVisible = ref(false)
const saving = ref(false)
const formRef = ref()
const form = reactive<Customer>({ customerNo: '', customerName: '', customerType: 1, waterUseType: 1, status: 0 })
const formRules = {
  customerNo: [{ required: true, message: '客户编号不能为空', trigger: 'blur' }],
  customerName: [{ required: true, message: '户名不能为空', trigger: 'blur' }]
}

const profileVisible = ref(false)
const profileData = ref<any>({})
const activeTab = ref('meter')

function statusText(s: number) {
  return s === 1 ? '暂停' : s === 2 ? '销户' : '正常'
}
function waterUseText(t: number) {
  return t === 2 ? '非居民' : t === 3 ? '特种' : '居民生活'
}
function billStatusText(s: number) {
  return s === 1 ? '已缴' : s === 2 ? '逾期' : s === 3 ? '作废' : '未缴'
}
function payStatusText(s: number) {
  return s === 2 ? '成功' : s === 4 ? '已退款' : '待支付'
}

async function loadData() {
  loading.value = true
  try {
    const params: any = { current: query.current, size: query.size }
    if (query.keyword) params.keyword = query.keyword
    if (query.companyCode) params.companyCode = query.companyCode
    if (query.status !== undefined) params.status = query.status
    const res = await pageCustomers(params)
    if (res.code === 200) {
      list.value = res.data?.records || []
      total.value = Number(res.data?.total) || 0
    }
  } finally {
    loading.value = false
  }
}

function openAdd() {
  Object.assign(form, { id: undefined, customerNo: '', customerName: '', phone: '', address: '', customerType: 1, waterUseType: 1, companyCode: '', remark: '', status: 0 })
  editVisible.value = true
}

function openEdit(row: Customer) {
  Object.assign(form, row)
  editVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    saving.value = true
    try {
      const res = form.id ? await updateCustomer({ ...form }) : await saveCustomer({ ...form })
      if (res.code === 200) {
        ElMessage.success(form.id ? '更新成功' : '新增成功')
        editVisible.value = false
        loadData()
      }
    } finally {
      saving.value = false
    }
  })
}

async function handleStatus(row: Customer, status: number) {
  try {
    await ElMessageBox.confirm(`确定将客户 ${row.customerName}（${row.customerNo}）置为「${statusText(status)}」？`, '提示', { type: 'warning' })
    const res = await updateCustomerStatus(row.id!, status)
    if (res.code === 200) {
      ElMessage.success('状态已更新')
      loadData()
    }
  } catch { /* 用户取消 */ }
}

async function handleDelete(row: Customer) {
  try {
    await ElMessageBox.confirm(`确定删除客户 ${row.customerName}（${row.customerNo}）？删除后不可恢复。`, '警告', { type: 'error' })
    const res = await deleteCustomer(row.id!)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      loadData()
    }
  } catch { /* 用户取消 */ }
}

/** 操作列下拉命令分发 */
function onRowCommand(cmd: string, row: Customer) {
  if (cmd === 'apply') openApply(row)
  else if (cmd === 'close') handleStatus(row, 2)
  else if (cmd === 'delete') handleDelete(row)
}

/* ---------- 档案变更申请（过户/销户审批流） ---------- */
const applyQuery = reactive({ current: 1, size: 10, status: undefined as number | undefined, applyType: undefined as number | undefined })
const applyList = ref<any[]>([])
const applyTotal = ref(0)
const applyPending = ref(0)
const applyLoading = ref(false)

const applyVisible = ref(false)
const applying = ref(false)
const applyFormRef = ref()
const applyForm = reactive<any>({ customerId: undefined, customerNo: '', oldOwner: '', applyType: 1, newOwner: '', newPhone: '', reason: '' })
const applyRules = {
  newOwner: [{ required: true, message: '新户名不能为空', trigger: 'blur' }],
  reason: [{ required: true, message: '申请原因不能为空', trigger: 'blur' }]
}

const auditVisible = ref(false)
const auditing = ref(false)
const auditRow = ref<any>(null)
const auditRemark = ref('')

function applyStatusText(s: number) {
  return s === 1 ? '已通过' : s === 2 ? '已驳回' : '待审核'
}

async function loadApplies() {
  applyLoading.value = true
  try {
    const params: any = { current: applyQuery.current, size: applyQuery.size }
    if (applyQuery.status !== undefined) params.status = applyQuery.status
    if (applyQuery.applyType !== undefined) params.applyType = applyQuery.applyType
    const res = await pageCustomerApplies(params)
    if (res.code === 200) {
      applyList.value = res.data?.records || []
      applyTotal.value = res.data?.total || 0
      applyPending.value = (applyList.value || []).filter((r: any) => r.status === 0).length
    }
  } finally {
    applyLoading.value = false
  }
}

function openApply(row: Customer) {
  Object.assign(applyForm, {
    customerId: row.id, customerNo: row.customerNo, oldOwner: row.customerName,
    applyType: 1, newOwner: '', newPhone: '', reason: ''
  })
  applyVisible.value = true
}

async function submitApply() {
  if (!applyFormRef.value) return
  await applyFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    applying.value = true
    try {
      const res = await createCustomerApply({ ...applyForm })
      if (res.code === 200) {
        ElMessage.success('申请已提交，等待审核')
        applyVisible.value = false
        pageTab.value = 'apply'
        loadApplies()
      }
    } finally {
      applying.value = false
    }
  })
}

function openAudit(row: any) {
  auditRow.value = row
  auditRemark.value = ''
  auditVisible.value = true
}

async function submitAudit(pass: boolean) {
  if (!auditRow.value) return
  auditing.value = true
  try {
    const res = await auditCustomerApply(auditRow.value.id, pass, auditRemark.value)
    if (res.code === 200) {
      ElMessage.success(pass ? '已通过并执行变更' : '已驳回')
      auditVisible.value = false
      loadApplies()
      loadData()
    }
  } finally {
    auditing.value = false
  }
}

watch(pageTab, (t) => {
  if (t === 'apply') loadApplies()
})

async function openProfile(row: Customer) {
  activeTab.value = 'meter'
  const res = await customerProfile(row.id!)
  if (res.code === 200) {
    profileData.value = res.data || {}
    profileVisible.value = true
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

onMounted(loadData)
</script>

<style scoped>
.customer-container { padding: 16px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.filter-form { margin-bottom: 4px; }
</style>
