<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>抄表管理</span>
        <div class="actions">
          <el-input
            v-model="query.companyCode"
            placeholder="按公司编码筛选"
            clearable
            style="width: 160px"
            @keyup.enter="onSearch"
            @clear="onSearch"
          />
          <el-select
            v-model="query.status"
            placeholder="全部状态"
            clearable
            style="width: 130px"
            @change="onSearch"
          >
            <el-option label="待出账" :value="0" />
            <el-option label="已出账" :value="1" />
            <el-option label="异常" :value="2" />
          </el-select>
          <!-- T3 备案：anomaly-count 角标为 T3 新增消费点（V7 BUTTON 4614「异常角标」既有能力，T1 备案未接） -->
          <el-tag v-if="anomalyCount > 0" type="danger" effect="plain">异常 {{ anomalyCount }} 条</el-tag>
          <el-button type="primary" plain @click="onSearch">查询</el-button>
          <el-button v-perms="'metering:meter:template'" type="info" :icon="Document" @click="handleDownloadTemplate">下载模板</el-button>
          <el-button v-perms="'metering:meter:import'" type="success" :icon="Upload" :loading="importing" @click="triggerImport">导入 Excel</el-button>
          <el-button v-perms="'metering:meter:export'" type="warning" :icon="Download" :loading="exporting" @click="handleExport">导出 Excel</el-button>
          <el-button v-perms="'metering:meter:submit'" type="primary" :icon="Plus" @click="openDialog">提交抄表</el-button>
        </div>
      </div>
    </template>

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="customerNo" label="用户编号" />
      <el-table-column prop="customerName" label="用户名" />
      <el-table-column prop="companyCode" label="公司" />
      <el-table-column prop="meterNo" label="表号" />
      <el-table-column prop="lastRead" label="上次读数" />
      <el-table-column prop="currentRead" label="本次读数" />
      <el-table-column prop="usageAmount" label="本期用量" />
      <el-table-column label="抄表时间">
        <template #default="{ row }">{{ fmtTime(row.readTime) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="110" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.status === 2" v-perms="'metering:meter:mark-normal'" link type="success" @click="handleMarkNormal(row)">标记正常</el-button>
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

  <!-- 隐藏的文件选择器 -->
  <input
    ref="fileInputRef"
    type="file"
    accept=".xlsx,.xls"
    style="display: none"
    @change="handleFileSelected"
  />

  <el-dialog v-model="dialogVisible" title="提交抄表记录" width="520px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="用户编号" prop="customerNo"><el-input v-model="form.customerNo" placeholder="如 CUST-001" /></el-form-item>
      <el-form-item label="用户名" prop="customerName"><el-input v-model="form.customerName" placeholder="如 张三" /></el-form-item>
      <el-form-item label="公司编码" prop="companyCode"><el-input v-model="form.companyCode" placeholder="如 HQ001" /></el-form-item>
      <el-form-item label="表号" prop="meterNo"><el-input v-model="form.meterNo" placeholder="如 METER-A001" /></el-form-item>
      <el-form-item label="上次读数" prop="lastRead"><el-input-number v-model="form.lastRead" :precision="2" :min="0" /></el-form-item>
      <el-form-item label="本次读数" prop="currentRead"><el-input-number v-model="form.currentRead" :precision="2" :min="0" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" @click="submit">提交</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Upload, Download, Document } from '@element-plus/icons-vue'
import { pageMeter, submitMeterRead, exportMeterExcel, importMeterExcel, downloadMeterTemplate, markNormal, meterAnomalyCount } from '@/api/meter'
import type { MeterReadRecord } from '@/types'
import { fmtTime } from '@/utils/format'

const list = ref<MeterReadRecord[]>([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ current: 1, size: 10, companyCode: '', status: undefined as number | undefined })
// T3 备案：anomaly-count 角标（后端 Result<Long>，Long→String 序列化故 Number() 兜底）
const anomalyCount = ref(0)

async function loadAnomalyCount() {
  const res = await meterAnomalyCount()
  if (res.code === 200) anomalyCount.value = Number(res.data) || 0
}

const exporting = ref(false)
const importing = ref(false)
const fileInputRef = ref<HTMLInputElement>()

const dialogVisible = ref(false)
const formRef = ref()
const formRules = {
  customerNo: [{ required: true, message: '用户编号不能为空', trigger: 'blur' }],
  companyCode: [{ required: true, message: '公司编码不能为空', trigger: 'blur' }],
  meterNo: [{ required: true, message: '表号不能为空', trigger: 'blur' }],
  currentRead: [{ required: true, validator: (rule: any, value: any, callback: any) => {
    if (value === null || value === undefined) callback(new Error('本次读数不能为空'))
    else if (form.lastRead !== null && value < form.lastRead) callback(new Error('本次读数不能小于上次读数'))
    else callback()
  }, trigger: 'blur' }]
}
const form = reactive<MeterReadRecord>({
  customerNo: '',
  customerName: '',
  companyCode: '',
  meterNo: '',
  lastRead: 0,
  currentRead: 0
})

function statusText(s: number) {
  return s === 1 ? '已出账' : s === 2 ? '异常' : '待出账'
}
function statusType(s: number) {
  return s === 1 ? 'success' : s === 2 ? 'danger' : 'info'
}

async function loadData() {
  loading.value = true
  try {
    // B2-6（T6）：companyCode 空串 omit 发送（对齐 customer/log 页 omit-empty 条件包含款；
    // 后端 page blank 本已安全，纯前端风格统一）
    const params: any = { current: query.current, size: query.size }
    if (query.companyCode) params.companyCode = query.companyCode
    if (query.status !== undefined) params.status = query.status
    const res = await pageMeter(params)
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
  Object.assign(form, { customerNo: '', customerName: '', companyCode: '', meterNo: '', lastRead: 0, currentRead: 0 })
  dialogVisible.value = true
}
async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    // T3 备案：后端 submitMeterRead 幂等键校验 readTime 必传（MeterReadServiceImpl L42-45「抄表幂等键缺失」），
    // 旧源页面本就无该输入项（旧仓库同缺陷）；提交时补当前本地时间。JacksonConfig 仅 Long→String、
    // 无 LocalDateTime 全局格式（application.yml 仅 time-zone）→ 解析口径取 ISO 'T' 形态（yyyy-MM-ddTHH:mm:ss）。
    const payload = { ...form, readTime: nowIsoLocal() }
    const res = await submitMeterRead(payload)
    if (res.code === 200) {
      ElMessage.success('抄表提交成功')
      dialogVisible.value = false
      loadData()
      loadAnomalyCount()
    }
  })
}

/** 本地时间 ISO 形态（东八区业务口径，避免 toISOString 的 UTC 偏移） */
function nowIsoLocal(): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

/** 导出 Excel */
async function handleExport() {
  exporting.value = true
  try {
    await exportMeterExcel()
    ElMessage.success('导出成功')
  } catch (e: any) {
    ElMessage.error(e?.message || '导出失败')
  } finally {
    exporting.value = false
  }
}

/** 下载导入模板 */
async function handleDownloadTemplate() {
  try {
    await downloadMeterTemplate()
    ElMessage.success('模板下载成功')
  } catch (e: any) {
    ElMessage.error(e?.message || '模板下载失败')
  }
}

/** 触发文件选择器 */
function triggerImport() {
  fileInputRef.value?.click()
}

/** 文件选中后上传导入 */
async function handleFileSelected(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  // 校验扩展名
  if (!/\.(xlsx|xls)$/i.test(file.name)) {
    ElMessage.error('仅支持 .xlsx / .xls 格式的 Excel 文件')
    input.value = ''
    return
  }
  importing.value = true
  try {
    const count = await importMeterExcel(file)
    ElMessage.success(`导入成功，共 ${count} 条记录`)
    loadData()
    loadAnomalyCount()
  } catch (e: any) {
    ElMessage.error(e?.message || '导入失败')
  } finally {
    importing.value = false
    input.value = ''  // 清空 input 以便重复选择同一文件
  }
}

/** 异常记录标记正常 */
async function handleMarkNormal(row: MeterReadRecord) {
  if (row.id === undefined) return
  try {
    await ElMessageBox.confirm(`确定将用户 ${row.customerNo} 的抄表记录标记为正常吗？`, '提示', { type: 'warning' })
  } catch {
    return // 用户取消
  }
  try {
    const res = await markNormal(row.id)
    if (res.code === 200) {
      ElMessage.success('已标记为正常')
      loadData()
      loadAnomalyCount()
    }
  } catch {
    // 失败由拦截器统一提示
  }
}

onMounted(() => {
  loadData()
  loadAnomalyCount()
})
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
