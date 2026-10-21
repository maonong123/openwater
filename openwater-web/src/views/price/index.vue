<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>阶梯水价管理</span>
        <!-- T3 备案：写端按钮挂 v-perms（R-W4；码=V7 BUTTON 4622/4623 种子逐字；seed 无 update 码，编辑同走 save） -->
        <!-- B2-5 甄别结论（T6）：save DTO=实体 WaterPriceTier（无独立 SaveRequest），含 status 字段
             （0停用/1启用，实体常量 STATUS_DISABLED/STATUS_ENABLED）；service=MP saveOrUpdate（编辑走
             updateById，null 字段不改）→ 写路径可表达停用/再启用（save DTO 含 status）。读路径盲区：
             list 端 listEnabled 仅返回启用档（PriceTierServiceImpl L82 eq status=1），停用档列表不可见、
             UI 无再达入口——再启用需 Phase ④ list 读扩展（status/includeDisabled 查询参数）；
             管理员误停用仅 DB 手工可恢复。列表状态列+弹窗状态 switch 均已在位（文案「停用/启用」=后端枚举注释逐字）。 -->
        <el-button v-perms="'metering:price:save'" type="primary" @click="openDialog">新增档位</el-button>
      </div>
    </template>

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
    const res = await listPriceTiers()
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
</style>
