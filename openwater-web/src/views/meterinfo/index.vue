<template>
  <div class="meterinfo-container">
    <!-- 表务统计 -->
    <el-row :gutter="12" class="stat-row">
      <el-col :span="4"><div class="stat-card"><div class="stat-value">{{ stats.total }}</div><div class="stat-label">水表总数</div></div></el-col>
      <el-col :span="4"><div class="stat-card ok"><div class="stat-value">{{ stats.inUse }}</div><div class="stat-label">在用</div></div></el-col>
      <el-col :span="4"><div class="stat-card warn"><div class="stat-value">{{ stats.fault }}</div><div class="stat-label">故障</div></div></el-col>
      <el-col :span="4"><div class="stat-card"><div class="stat-value">{{ stats.suspended }}</div><div class="stat-label">停用</div></div></el-col>
      <el-col :span="4"><div class="stat-card"><div class="stat-value">{{ stats.removed + stats.scrapped }}</div><div class="stat-label">拆除/报废</div></div></el-col>
      <el-col :span="4"><div class="stat-card" :class="(stats.faultRate ?? 0) > 5 ? 'bad' : 'ok'">
        <div class="stat-value">{{ stats.faultRate ?? 0 }}%</div><div class="stat-label">故障率</div></div></el-col>
    </el-row>

    <el-card>
      <template #header>
        <div class="card-header">
          <span>表务管理</span>
          <div>
            <!-- T5（B2-2）：变更台账入口（跳 V5 4530「表务台账」独立页 /asset/meter/changes）；
                 码=V5 BUTTON 4526「表务流水」asset:meter:changes 种子逐字（changes 读端权限） -->
            <el-button v-perms="'asset:meter:changes'" @click="router.push('/asset/meter/changes')">变更台账</el-button>
            <!-- T3 备案：写端按钮挂 v-perms（R-W4；码=V5 BUTTON 4522/4523/4525/4524 种子逐字） -->
            <el-button v-perms="'asset:meter:save'" type="primary" :icon="Plus" @click="openAdd">新装水表</el-button>
          </div>
        </div>
      </template>

      <el-form :model="query" inline class="filter-form" @submit.prevent="onSearch">
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="表号 / 客户 / 位置" clearable style="width: 190px" @keyup.enter="onSearch" />
        </el-form-item>
        <el-form-item label="公司">
          <el-input v-model="query.companyCode" placeholder="公司编码" clearable style="width: 120px" @keyup.enter="onSearch" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 110px" @change="onSearch">
            <el-option label="在用" :value="0" />
            <el-option label="停用" :value="1" />
            <el-option label="故障" :value="2" />
            <el-option label="已拆除" :value="3" />
            <el-option label="已报废" :value="4" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="onSearch">查询</el-button>
        </el-form-item>
      </el-form>

      <el-table :data="list" stripe v-loading="loading" border>
        <el-table-column prop="meterNo" label="表号" width="122" />
        <el-table-column prop="meterModel" label="型号" width="92" />
        <el-table-column prop="manufacturer" label="厂商" width="92" />
        <el-table-column prop="caliber" label="口径" width="64" align="center" />
        <el-table-column prop="customerNo" label="所属客户" width="104" />
        <el-table-column prop="installAddress" label="安装位置" min-width="120" show-overflow-tooltip />
        <el-table-column label="安装日期" width="100" align="center">
          <template #default="{ row }">{{ (row.installDate || '').slice(0, 10) || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="86" align="center">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right" align="center">
          <template #default="{ row }">
            <el-button v-perms="'asset:meter:update'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="row.status === 0 || row.status === 2" v-perms="'asset:meter:change'" link type="warning" @click="openChange(row)">换表</el-button>
            <el-dropdown style="margin-left: 6px; vertical-align: middle" @command="(cmd: string) => onRowCommand(cmd, row)">
              <el-button link type="primary">更多<el-icon><ArrowDown /></el-icon></el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <!-- T3 备案：维修完成走 change 端点（asset:meter:change）；停用/报废走 status 端点（asset:meter:status） -->
                  <el-dropdown-item v-if="row.status === 2" v-perms="'asset:meter:change'" command="repair">维修完成</el-dropdown-item>
                  <el-dropdown-item v-perms="'asset:meter:status'" command="suspend">停用</el-dropdown-item>
                  <el-dropdown-item v-perms="'asset:meter:status'" command="scrap" divided>报废</el-dropdown-item>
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

    <!-- 新装/编辑 -->
    <el-dialog v-model="editVisible" :title="form.id ? '编辑水表' : '新装水表'" width="540px">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
        <el-form-item label="表号" prop="meterNo">
          <el-input v-model="form.meterNo" placeholder="如 METER-A001" :disabled="!!form.id" />
        </el-form-item>
        <el-form-item label="型号"><el-input v-model="form.meterModel" placeholder="如 LXSG-20E" /></el-form-item>
        <el-form-item label="厂商"><el-input v-model="form.manufacturer" /></el-form-item>
        <el-form-item label="口径">
          <el-select v-model="form.caliber" style="width: 100%">
            <el-option v-for="c in ['DN15', 'DN20', 'DN25', 'DN32', 'DN40', 'DN50']" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="所属客户"><el-input v-model="form.customerNo" placeholder="客户编号，如 CUST-001" /></el-form-item>
        <el-form-item label="公司编码"><el-input v-model="form.companyCode" placeholder="如 HQ001" /></el-form-item>
        <el-form-item label="安装日期">
          <el-date-picker v-model="form.installDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="安装位置"><el-input v-model="form.installAddress" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 换表 -->
    <el-dialog v-model="changeVisible" title="换表" width="480px">
      <el-alert :title="`原表：${changeForm.oldMeterNo}`" type="warning" :closable="false" style="margin-bottom: 16px" />
      <el-form ref="changeFormRef" :model="changeForm" :rules="changeRules" label-width="90px">
        <el-form-item label="新表号" prop="newMeterNo">
          <el-input v-model="changeForm.newMeterNo" placeholder="新表编号（自动建档为在用）" />
        </el-form-item>
        <el-form-item label="换表原因">
          <el-input v-model="changeForm.reason" type="textarea" :rows="2" placeholder="如：表盘卡死 / 周期更换" />
        </el-form-item>
      </el-form>
      <div class="change-tip">换表完成后：新表自动建档为「在用」，原表转为「已拆除」，并写入表务流转记录。</div>
      <template #footer>
        <el-button @click="changeVisible = false">取消</el-button>
        <el-button type="primary" :loading="changing" @click="submitChange">确认换表</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Plus, ArrowDown } from '@element-plus/icons-vue'
import {
  pageMeters, saveMeter, updateMeter, updateMeterStatus, changeMeter, meterStats,
  type MeterInfo
} from '@/api/meterinfo'

// T5（B2-2）：变更台账入口跳转（router.push('/asset/meter/changes')，独立台账页）
const router = useRouter()

const query = reactive({ current: 1, size: 10, keyword: '', companyCode: '', status: undefined as number | undefined })
const list = ref<MeterInfo[]>([])
const total = ref(0)
const loading = ref(false)
const stats = ref<any>({ total: 0, inUse: 0, suspended: 0, fault: 0, removed: 0, scrapped: 0, faultRate: 0 })

const editVisible = ref(false)
const saving = ref(false)
const formRef = ref()
const form = reactive<MeterInfo>({ meterNo: '', status: 0 })
const formRules = {
  meterNo: [{ required: true, message: '表号不能为空', trigger: 'blur' }]
}

const changeVisible = ref(false)
const changing = ref(false)
const changeFormRef = ref()
const changeForm = reactive({ oldMeterNo: '', newMeterNo: '', customerNo: '', companyCode: '', changeType: 1, reason: '' })
const changeRules = {
  newMeterNo: [{ required: true, message: '新表号不能为空', trigger: 'blur' }]
}

function statusText(s: number) {
  return ['在用', '停用', '故障', '已拆除', '已报废'][s] ?? String(s)
}
function statusType(s: number) {
  return s === 0 ? 'success' : s === 2 ? 'danger' : s === 1 ? 'warning' : 'info'
}

async function loadData() {
  loading.value = true
  try {
    const params: any = { current: query.current, size: query.size }
    if (query.keyword) params.keyword = query.keyword
    if (query.companyCode) params.companyCode = query.companyCode
    if (query.status !== undefined) params.status = query.status
    const res = await pageMeters(params)
    if (res.code === 200) {
      list.value = res.data?.records || []
      total.value = Number(res.data?.total) || 0
    }
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  const res = await meterStats()
  if (res.code === 200 && res.data) stats.value = res.data
}

function openAdd() {
  Object.assign(form, { id: undefined, meterNo: '', meterModel: '', manufacturer: '', caliber: 'DN20', customerNo: '', companyCode: '', installDate: '', installAddress: '', remark: '', status: 0 })
  editVisible.value = true
}

function openEdit(row: MeterInfo) {
  Object.assign(form, row)
  editVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    saving.value = true
    try {
      const res = form.id ? await updateMeter({ ...form }) : await saveMeter({ ...form })
      if (res.code === 200) {
        ElMessage.success(form.id ? '更新成功' : '新装成功')
        editVisible.value = false
        await Promise.all([loadData(), loadStats()])
      }
    } finally {
      saving.value = false
    }
  })
}

function openChange(row: MeterInfo) {
  Object.assign(changeForm, {
    oldMeterNo: row.meterNo, newMeterNo: '', customerNo: row.customerNo,
    companyCode: row.companyCode, changeType: 1, reason: ''
  })
  changeVisible.value = true
}

async function submitChange() {
  if (!changeFormRef.value) return
  await changeFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    changing.value = true
    try {
      const res = await changeMeter({ ...changeForm })
      if (res.code === 200) {
        ElMessage.success('换表完成')
        changeVisible.value = false
        await Promise.all([loadData(), loadStats()])
      }
    } finally {
      changing.value = false
    }
  })
}

async function handleStatus(row: MeterInfo, status: number) {
  try {
    await ElMessageBox.confirm(`确定将水表 ${row.meterNo} 置为「${statusText(status)}」？`, '提示', { type: 'warning' })
    const res = await updateMeterStatus(row.id!, status)
    if (res.code === 200) {
      ElMessage.success('状态已更新')
      await Promise.all([loadData(), loadStats()])
    }
  } catch { /* 用户取消 */ }
}

/** 维修完成：走流转记录（type=2） */
async function handleRepair(row: MeterInfo) {
  try {
    await ElMessageBox.confirm(`确认水表 ${row.meterNo} 维修完成并恢复在用？`, '提示', { type: 'info' })
    const res = await changeMeter({ oldMeterNo: row.meterNo, changeType: 2, reason: '维修完成恢复在用' })
    if (res.code === 200) {
      ElMessage.success('维修完成')
      await Promise.all([loadData(), loadStats()])
    }
  } catch { /* 用户取消 */ }
}

function onRowCommand(cmd: string, row: MeterInfo) {
  if (cmd === 'repair') handleRepair(row)
  else if (cmd === 'suspend') handleStatus(row, 1)
  else if (cmd === 'scrap') handleStatus(row, 4)
}

function onSearch() {
  query.current = 1
  loadData()
}

onMounted(() => {
  loadData()
  loadStats()
})
</script>

<style scoped>
.meterinfo-container { padding: 16px; }
.stat-row { margin-bottom: 16px; }
.stat-card {
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 12px 0;
  text-align: center;
  border-top: 3px solid var(--el-color-primary);
}
.stat-card.ok { border-top-color: #67c23a; }
.stat-card.warn { border-top-color: #e6a23c; }
.stat-card.bad { border-top-color: #f56c6c; }
.stat-card.bad .stat-value { color: #f56c6c; }
.stat-value { font-size: 24px; font-weight: 700; color: #303133; }
.stat-label { font-size: 13px; color: #909399; margin-top: 2px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.filter-form { margin-bottom: 4px; }
.change-tip { font-size: 12px; color: #909399; margin-bottom: 8px; }
</style>
