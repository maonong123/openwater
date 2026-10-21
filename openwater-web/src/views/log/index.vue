<template>
  <div class="log-container">
    <el-card>
      <template #header>
        <span>操作日志</span>
      </template>

      <!-- T1-R：quality 评审整改——旧「模块/操作人」下拉筛选依赖死端点 /log/log/modules|operators（后端无对应）砍除；
           T5（B2-3）：module/username 文本筛选补建（oper-page 实参同名，LogQueryController 实码），空串 omit 发送。 -->
      <!-- T1-R：quality 评审整改——旧「模块/操作人」下拉筛选依赖死端点 /log/log/modules|operators（后端无对应）砍除。
           T5（B2-3）：module/username 文本筛选补建（oper-page 实参同名，LogQueryController 实码）；
           空串 omit 发送（customer 页 omit-empty 同款）。 -->
      <el-form :model="query" inline @submit.prevent="onSearch" class="filter-form">
        <el-form-item label="模块">
          <el-input v-model="query.module" placeholder="如 asset / system" clearable style="width: 150px" @keyup.enter="onSearch" @clear="onSearch" />
        </el-form-item>
        <el-form-item label="操作人">
          <el-input v-model="query.username" placeholder="用户名" clearable style="width: 150px" @keyup.enter="onSearch" @clear="onSearch" />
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

      <!-- T1-R：列字段以 SysOperLog 实体真值为准（module/action/target/username/ip/success/costMs/createTime）；
           旧 requestUrl 列与 errorMsg 详情弹窗无实体字段对应，随之砍除。 -->
      <el-table :data="list" stripe v-loading="loading" border>
        <el-table-column prop="module" label="模块" min-width="140">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ row.module || '-' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="action" label="动作" width="120" />
        <el-table-column prop="target" label="操作对象" min-width="200" show-overflow-tooltip />
        <el-table-column prop="username" label="操作人" width="140">
          <template #default="{ row }">{{ row.username || '-' }}</template>
        </el-table-column>
        <el-table-column prop="ip" label="IP" width="140">
          <template #default="{ row }">{{ row.ip || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="row.success === 1 ? 'success' : 'danger'" size="small">
              {{ row.success === 1 ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="耗时" width="110" align="right" sortable="custom">
          <template #default="{ row }">
            <span :class="costClass(row.costMs)">{{ row.costMs ?? 0 }} ms</span>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="180">
          <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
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
// T1-R：quality 评审整改——整页重接后端真值 GET /api/system/log/oper-page（LogQueryController 实码取证）。
// 旧 4 死端点处置：/log/log/page→oper-page 适配；/log/log/modules|operators 无对应→筛选控件砍除；
// /log/log/export 无对应→导出按钮砍除（后端无日志导出端点）。
import { reactive, ref, onMounted } from 'vue'
import { Search, Refresh } from '@element-plus/icons-vue'
import { operPage, type SysOperLog } from '@/api/systemLog'
import { fmtTime } from '@/utils/format'

const query = reactive({
  current: 1,
  size: 10,
  module: '',
  username: '',
  status: undefined as number | undefined,
  sort: 'time_desc'
})
const list = ref<SysOperLog[]>([])
const total = ref(0)
const loading = ref(false)

async function loadData() {
  loading.value = true
  try {
    const params: any = {
      current: query.current,
      size: query.size
    }
    if (query.status !== undefined) params.success = query.status
    // T5（B2-3）：空串 omit 发送（对齐 customer 页 omit-empty 风格）
    if (query.module) params.module = query.module
    if (query.username) params.username = query.username
    const res = await operPage(params)
    if (res.code === 200) {
      const records: SysOperLog[] = res.data?.records || []
      // 前端排序（仅当页，旧页同款行为；默认 time_desc 沿用后端 create_time 倒序不再重排）
      if (query.sort === 'time_asc') {
        records.sort((a, b) => new Date(a.createTime || 0).getTime() - new Date(b.createTime || 0).getTime())
      } else if (query.sort === 'cost_desc') {
        records.sort((a, b) => (b.costMs || 0) - (a.costMs || 0))
      } else if (query.sort === 'cost_asc') {
        records.sort((a, b) => (a.costMs || 0) - (b.costMs || 0))
      }
      list.value = records
      total.value = Number(res.data?.total) || 0
    }
  } finally {
    loading.value = false
  }
}

function onSearch() {
  query.current = 1
  loadData()
}

function onReset() {
  query.module = ''
  query.username = ''
  query.status = undefined
  query.sort = 'time_desc'
  query.current = 1
  loadData()
}

function costClass(ms: number) {
  if (ms < 200) return 'cost-fast'
  if (ms < 1000) return 'cost-ok'
  return 'cost-slow'
}

onMounted(() => {
  loadData()
})
</script>

<style scoped>
.log-container { padding: 16px; }
.filter-form { margin-bottom: 12px; }
.cost-fast { color: #67c23a; }
.cost-ok { color: #e6a23c; }
.cost-slow { color: #f56c6c; font-weight: 600; }
</style>
