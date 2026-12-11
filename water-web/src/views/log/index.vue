<template>
  <div class="log-container">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>操作日志</span>
          <div>
            <el-button type="warning" :loading="exporting" @click="handleExport">导出 Excel</el-button>
          </div>
        </div>
      </template>

      <el-form :model="query" inline @submit.prevent="onSearch" class="filter-form">
        <el-form-item label="模块">
          <el-select v-model="query.module" placeholder="全部模块" clearable filterable style="width: 160px">
            <el-option v-for="m in modules" :key="m" :label="m" :value="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="操作人">
          <el-select v-model="query.operatorName" placeholder="全部操作人" clearable filterable style="width: 160px">
            <el-option v-for="o in operators" :key="o.userId || o.userName" :label="operatorLabel(o)" :value="o.userName" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 110px">
            <el-option label="成功" :value="1" />
            <el-option label="失败" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="query.sort" style="width: 150px">
            <el-option label="时间倒序" value="time_desc" />
            <el-option label="时间正序" value="time_asc" />
            <el-option label="耗时降序" value="cost_desc" />
            <el-option label="耗时升序" value="cost_asc" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="onSearch">查询</el-button>
          <el-button :icon="Refresh" @click="onReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table :data="list" stripe v-loading="loading" border>
        <el-table-column prop="module" label="模块" width="120">
          <template #default="{ row }">
            <el-tag size="small" :type="moduleType(row.module)">{{ row.module || '-' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="operation" label="操作" min-width="140" />
        <el-table-column prop="requestUrl" label="URL" min-width="220" show-overflow-tooltip />
        <el-table-column label="操作人" width="180">
          <template #default="{ row }">
            <span :class="row.operatorName === '系统' ? 'sys-op' : ''">{{ operatorDisplayName(row.operatorName) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="ip" label="IP" width="140" />
        <el-table-column label="状态" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
              {{ row.status === 1 ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="耗时" width="110" align="right" sortable="custom">
          <template #default="{ row }">
            <span :class="costClass(row.costTime)">{{ row.costTime }} ms</span>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="180">
          <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="详情" width="80" align="center" v-if="hasError">
          <template #default="{ row }">
            <el-button v-if="row.status === 0" type="danger" link @click="showError(row)">查看</el-button>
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

    <el-dialog v-model="errorDialogVisible" title="错误详情" width="600px">
      <pre class="error-msg">{{ currentError }}</pre>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { Search, Refresh } from '@element-plus/icons-vue'
import { request } from '@/api/request'
import { fmtTime } from '@/utils/format'
import { downloadGet } from '@/utils/download'

const query = reactive({
  current: 1,
  size: 10,
  module: '',
  operatorName: '',
  status: undefined as number | undefined,
  sort: 'time_desc'
})
const list = ref<any[]>([])
const total = ref(0)
const loading = ref(false)
const modules = ref<string[]>([])
const operators = ref<Array<{ userId: number | null; userName: string; roleName?: string }>>([])

/** 操作人姓名 -> 职位（角色名）映射，供列表列展示 */
const roleByName = computed(() => {
  const map: Record<string, string> = {}
  for (const o of operators.value) {
    if (o.roleName) map[o.userName] = o.roleName
  }
  return map
})

/** 下拉框选项文案：仅显示职位，无职位时回退用户名 */
function operatorLabel(o: { userName: string; roleName?: string }) {
  return o.roleName || o.userName
}

/** 列表操作人展示文案：仅显示职位，无职位时回退操作人名 */
function operatorDisplayName(name?: string) {
  if (!name) return '未识别'
  return roleByName.value[name] || name
}

const errorDialogVisible = ref(false)
const currentError = ref('')
const hasError = computed(() => list.value.some(r => r.status === 0))

async function loadData() {
  loading.value = true
  try {
    const params: any = {
      current: query.current,
      size: query.size
    }
    if (query.module) params.module = query.module
    if (query.operatorName) params.operatorName = query.operatorName
    if (query.status !== undefined) params.status = query.status
    const res = await request({ url: '/log/log/page', method: 'get', params })
    if (res.code === 200) {
      let records: any[] = res.data?.records || []
      // 前端排序
      if (query.sort === 'time_asc') {
        records.sort((a, b) => new Date(a.createTime).getTime() - new Date(b.createTime).getTime())
      } else if (query.sort === 'cost_desc') {
        records.sort((a, b) => (b.costTime || 0) - (a.costTime || 0))
      } else if (query.sort === 'cost_asc') {
        records.sort((a, b) => (a.costTime || 0) - (b.costTime || 0))
      }
      list.value = records
      total.value = Number(res.data?.total) || 0
    }
  } finally {
    loading.value = false
  }
}

async function loadModules() {
  const res = await request({ url: '/log/log/modules', method: 'get' })
  if (res.code === 200) modules.value = res.data || []
}

async function loadOperators() {
  const res = await request({ url: '/log/log/operators', method: 'get' })
  if (res.code === 200) operators.value = res.data || []
}

const exporting = ref(false)
async function handleExport() {
  exporting.value = true
  try {
    await downloadGet('/api/log/log/export', {
      module: query.module || undefined,
      operatorName: query.operatorName || undefined,
      status: query.status
    }, '操作日志.xlsx')
  } finally {
    exporting.value = false
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

function onReset() {
  query.module = ''
  query.operatorName = ''
  query.status = undefined
  query.sort = 'time_desc'
  query.current = 1
  loadData()
}

function moduleType(m: string) {
  const map: Record<string, string> = {
    '用户管理': 'success',
    '供水公司': 'success',
    '抄表管理': 'primary',
    '账单管理': 'warning',
    '支付管理': 'warning',
    'IC卡管理': 'info',
    '对账管理': 'info',
    '数据接入': 'danger'
  }
  return map[m] || ''
}

function costClass(ms: number) {
  if (ms < 200) return 'cost-fast'
  if (ms < 1000) return 'cost-ok'
  return 'cost-slow'
}

function showError(row: any) {
  currentError.value = row.errorMsg || '无错误信息'
  errorDialogVisible.value = true
}

onMounted(() => {
  loadModules()
  loadOperators()
  loadData()
})
</script>

<style scoped>
.log-container { padding: 16px; }
.filter-form { margin-bottom: 12px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.sys-op { color: #909399; font-style: italic; }
.cost-fast { color: #67c23a; }
.cost-ok { color: #e6a23c; }
.cost-slow { color: #f56c6c; font-weight: 600; }
.error-msg { background: #fdf6ec; padding: 12px; border-radius: 4px; max-height: 400px; overflow: auto; white-space: pre-wrap; word-break: break-all; }
</style>
