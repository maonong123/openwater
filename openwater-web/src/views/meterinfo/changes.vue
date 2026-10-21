<template>
  <div class="changes-container">
    <el-card>
      <template #header>
        <span>表务台账</span>
      </template>

      <!-- T5（B2-2）：筛选参数对齐 MeterInfoController.changes 实码（customerNo/meterNo 均可空、精确 eq，
           meterNo 命中原表号 OR 新表号）；空串 omit 发送（customer 页 omit-empty 同款）。 -->
      <el-form :model="query" inline class="filter-form" @submit.prevent="onSearch">
        <el-form-item label="表号">
          <el-input v-model="query.meterNo" placeholder="原表号 / 新表号（精确）" clearable style="width: 190px" @keyup.enter="onSearch" @clear="onSearch" />
        </el-form-item>
        <el-form-item label="客户编号">
          <el-input v-model="query.customerNo" placeholder="客户编号（精确）" clearable style="width: 160px" @keyup.enter="onSearch" @clear="onSearch" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="onSearch">查询</el-button>
          <el-button :icon="Refresh" @click="onReset">重置</el-button>
        </el-form-item>
      </el-form>

      <!-- T5（B2-2）：列对齐 MeterChange 实体真值（oldMeterNo/newMeterNo/customerNo/changeType/reason/operator
           + MpBaseEntity.createTime）；changeType 文案 1换表/2维修/3拆表（实体常量）；时间 fmtTime。 -->
      <el-table :data="paged" stripe v-loading="loading" border>
        <el-table-column type="index" label="#" width="50" :index="indexMethod" />
        <el-table-column prop="oldMeterNo" label="原表号" width="130" />
        <el-table-column prop="newMeterNo" label="新表号" width="130">
          <template #default="{ row }">{{ row.newMeterNo || '-' }}</template>
        </el-table-column>
        <el-table-column prop="customerNo" label="客户编号" width="130">
          <template #default="{ row }">{{ row.customerNo || '-' }}</template>
        </el-table-column>
        <el-table-column label="变更类型" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="changeTypeTag(row.changeType)" size="small">{{ changeTypeText(row.changeType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="原因" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.reason || '-' }}</template>
        </el-table-column>
        <el-table-column prop="operator" label="操作人" width="120">
          <template #default="{ row }">{{ row.operator || '-' }}</template>
        </el-table-column>
        <el-table-column label="时间" width="180">
          <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
        </el-table-column>
      </el-table>

      <!-- T5（B2-2）备案：changes 实码返回 List<MeterChange>（非 PageResult，且 LIMIT 20 硬截断）——
           分页为内存分页（数据面≤20 行）；Number() 兜底口径保留于 total 装配。 -->
      <el-pagination
        v-model:current-page="query.current"
        v-model:page-size="query.size"
        :total="total"
        :page-sizes="[10, 20, 50, 100]"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="onSizeChange"
        style="margin-top: 16px"
      />
    </el-card>
  </div>
</template>

<script setup lang="ts">
// T5（B2-2）：独立「表务台账」页落地（V5 4530「表务台账」path /asset/meter/changes，P3 死路由收口）。
// 实码取证 MeterInfoController.changes（module-asset）：GET /api/asset/meter/changes，
// params customerNo/meterNo 均可空且精确 eq（meterNo 命中原表号 OR 新表号），createTime 倒序、
// LIMIT 20 硬截断 → 返回 List<MeterChange>（非 PageResult）。
// 权限：读端挂 asset:meter:changes（V5 BUTTON 4526「表务流水」种子逐字）。
import { computed, reactive, ref, onMounted } from 'vue'
import { Search, Refresh } from '@element-plus/icons-vue'
import { meterChanges, type MeterChange } from '@/api/meterinfo'
import { fmtTime } from '@/utils/format'

const query = reactive({ meterNo: '', customerNo: '', current: 1, size: 10 })
const list = ref<MeterChange[]>([])
const total = ref(0)
const loading = ref(false)

// 内存分页（服务端 LIMIT 20 数据面）
const paged = computed(() => list.value.slice((query.current - 1) * query.size, query.current * query.size))

async function loadData() {
  loading.value = true
  try {
    const params: { customerNo?: string; meterNo?: string } = {}
    if (query.meterNo) params.meterNo = query.meterNo
    if (query.customerNo) params.customerNo = query.customerNo
    const res = await meterChanges(params)
    if (res.code === 200) {
      const rows: MeterChange[] = res.data || []
      list.value = rows
      total.value = Number(rows.length) || 0
      // LIMIT 20 数据面下当前页越界回卷（筛选后行数 < 当前页起点）
      if (query.current > 1 && (query.current - 1) * query.size >= total.value) query.current = 1
    }
  } finally {
    loading.value = false
  }
}

/** changeType 文案（MeterChange 实体常量真值：1换表 2维修 3拆表） */
function changeTypeText(t: number) {
  return ({ 1: '换表', 2: '维修', 3: '拆表' } as Record<number, string>)[Number(t)] ?? String(t)
}

function changeTypeTag(t: number): 'warning' | 'success' | 'info' {
  const n = Number(t)
  return n === 1 ? 'warning' : n === 2 ? 'success' : 'info'
}

/** 跨页连续序号 */
function indexMethod(i: number) {
  return (query.current - 1) * query.size + i + 1
}

function onSizeChange() {
  query.current = 1
}

function onSearch() {
  query.current = 1
  loadData()
}

function onReset() {
  query.meterNo = ''
  query.customerNo = ''
  query.current = 1
  loadData()
}

onMounted(() => {
  loadData()
})
</script>

<style scoped>
.changes-container { padding: 16px; }
.filter-form { margin-bottom: 12px; }
</style>
