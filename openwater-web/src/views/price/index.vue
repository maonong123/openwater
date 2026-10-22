<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>阶梯水价管理</span>
        <!-- B2-5 甄别结论（T6）→ Phase ④ P4-A2 收口：list 扩 status 查询参（null=仅启用兼容现行为；
             0=停用档 1=启用档），停用档可见→再启用走既有编辑弹窗 status switch。 -->
        <!-- T3 备案：写端按钮挂 v-perms（R-W4；码=V7 BUTTON 4622/4623 种子逐字；seed 无 update 码，编辑同走 save） -->
        <el-button v-perms="'metering:price:save'" type="primary" @click="openDialog">新增档位</el-button>
      </div>
    </template>

    <!-- P4-A2：状态筛选（全部=不发参/启用=1/停用=0） -->
    <el-form inline class="filter-bar" @submit.prevent>
      <el-form-item label="状态">
        <el-select v-model="statusFilter" style="width: 120px" @change="loadData">
          <el-option label="全部(启用)" :value="null" />
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
      </el-form-item>
    </el-form>

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="tierName" label="档位名" />
      <el-table-column prop="minTon" label="起始水量(吨)" />
      <el-table-column label="截止水量(吨)">
        <template #default="{ row }">{{ row.maxTon == null ? '无上限' : row.maxTon }}</template>
      </el-table-column>
      <el-table-column prop="pricePerTon" label="单价(元/吨)" />
      <el-table-column label="适用公司">
        <template #default="{ row }">{{ row.companyCode || '通用' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'info' : 'success'">{{ row.status === 0 ? '停用' : '启用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140">
        <template #default="{ row }">
          <el-button v-perms="'metering:price:save'" size="small" type="primary" link @click="openDialog(row)">编辑</el-button>
          <el-button v-perms="'metering:price:delete'" size="small" type="danger" link @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-card>

  <el-dialog v-model="dialogVisible" :title="form.id ? '编辑档位' : '新增档位'" width="520px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="档位名" prop="tierName">
        <el-input v-model="form.tierName" placeholder="如 第一阶梯" />
      </el-form-item>
      <el-form-item label="起始水量" prop="minTon">
        <el-input-number v-model="form.minTon" :precision="2" :min="0" placeholder="吨" />
      </el-form-item>
      <el-form-item label="截止水量" prop="maxTon">
        <el-input-number v-model="form.maxTon" :precision="2" :min="0" placeholder="留空表示无上限" />
      </el-form-item>
      <el-form-item label="单价" prop="pricePerTon">
        <el-input-number v-model="form.pricePerTon" :precision="4" :min="0" :step="0.1" placeholder="元/吨" />
      </el-form-item>
      <el-form-item label="适用公司" prop="companyCode">
        <el-input v-model="form.companyCode" placeholder="留空表示通用（全部公司）" />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-switch v-model="form.status" :active-value="1" :inactive-value="0" inline-prompt active-text="启用" inactive-text="停用" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listPriceTiers, savePriceTier, deletePriceTier, type WaterPriceTier } from '@/api/price'

const list = ref<WaterPriceTier[]>([])
const loading = ref(false)
// P4-A2 状态筛选：spec 定稿「全部=不发参/启用=1/停用=0」——全部沿用现行为（后端缺省仅启用），
// 停用档经「停用」项可见；默认展示启用档（现行为不变）。
const statusFilter = ref<number | null>(null)

const dialogVisible = ref(false)
const formRef = ref()
const formRules = {
  tierName: [{ required: true, message: '档位名不能为空', trigger: 'blur' }],
  minTon: [
    {
      required: true,
      validator: (_rule: any, value: any, callback: any) => {
        if (value === null || value === undefined || value === '') return callback(new Error('起始水量不能为空'))
        if (Number(value) < 0) return callback(new Error('起始水量必须≥0'))
        callback()
      },
      trigger: 'blur'
    }
  ],
  pricePerTon: [
    {
      required: true,
      validator: (_rule: any, value: any, callback: any) => {
        if (value === null || value === undefined || value === '') return callback(new Error('单价不能为空'))
        if (Number(value) <= 0) return callback(new Error('单价必须大于0'))
        callback()
      },
      trigger: 'blur'
    }
  ]
}
const form = reactive<WaterPriceTier>({
  id: undefined,
  tierName: '',
  minTon: 0,
  maxTon: null,
  pricePerTon: 0,
  companyCode: null,
  status: 1
})

async function loadData() {
  loading.value = true
  try {
    // P4-A2：全部=null 不发参（兼容现行为）；0/1 按值过滤
    const res = await listPriceTiers(undefined, statusFilter.value === null ? undefined : statusFilter.value)
    if (res.code === 200) {
      list.value = res.data || []
    }
  } finally {
    loading.value = false
  }
}

function openDialog(row?: WaterPriceTier) {
  Object.assign(form, {
    id: row?.id,
    tierName: row?.tierName ?? '',
    minTon: row?.minTon ?? 0,
    maxTon: row?.maxTon ?? null,
    pricePerTon: row?.pricePerTon ?? 0,
    companyCode: row?.companyCode ?? null,
    status: row?.status ?? 1
  })
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    const payload: WaterPriceTier = {
      ...form,
      maxTon: form.maxTon === undefined || (form.maxTon as unknown) === '' ? null : form.maxTon,
      companyCode: form.companyCode === '' ? null : form.companyCode
    }
    const res = await savePriceTier(payload)
    if (res.code === 200) {
      ElMessage.success('保存成功')
      dialogVisible.value = false
      loadData()
    }
  })
}

async function handleDelete(row: WaterPriceTier) {
  if (!row.id) return
  try {
    await ElMessageBox.confirm(`确定删除档位「${row.tierName}」吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  const res = await deletePriceTier(row.id)
  if (res.code === 200) {
    ElMessage.success('删除成功')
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
.filter-bar {
  margin-bottom: 8px;
}
</style>
