<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>供水公司管理</span>
        <el-button type="primary" @click="openDialog">登记公司</el-button>
      </div>
    </template>

    <el-form :inline="true" :model="query">
      <el-form-item label="公司层级">
        <el-select v-model="query.level" placeholder="全部" clearable style="width: 160px" @change="loadData">
          <el-option label="总公司" :value="1" />
          <el-option label="二级供水公司" :value="2" />
          <el-option label="三级供水公司" :value="3" />
        </el-select>
      </el-form-item>
    </el-form>

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="companyCode" label="公司编码" />
      <el-table-column prop="companyName" label="公司名称" />
      <el-table-column label="层级" width="120">
        <template #default="{ row }">
          <el-tag>{{ levelText(row.companyLevel) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'info' : 'success'">{{ row.status === 0 ? '停用' : '启用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="parentCode" label="上级公司" />
      <el-table-column prop="province" label="省" />
      <el-table-column prop="city" label="市" />
      <el-table-column prop="manager" label="负责人" />
      <el-table-column prop="phone" label="联系电话" />
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link :type="row.status === 0 ? 'success' : 'warning'" @click="handleToggleStatus(row)">
            {{ row.status === 0 ? '启用' : '停用' }}
          </el-button>
          <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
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

  <el-dialog v-model="dialogVisible" :title="editingId ? '编辑供水公司' : '登记供水公司'" width="500px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="公司编码" prop="companyCode">
        <el-input v-model="form.companyCode" placeholder="如 HQ001" />
      </el-form-item>
      <el-form-item label="公司名称" prop="companyName">
        <el-input v-model="form.companyName" placeholder="如 自来水总公司" />
      </el-form-item>
      <el-form-item label="层级" prop="companyLevel">
        <el-select v-model="form.companyLevel" style="width: 100%">
          <el-option label="总公司" :value="1" />
          <el-option label="二级供水公司" :value="2" />
          <el-option label="三级供水公司" :value="3" />
        </el-select>
      </el-form-item>
      <el-form-item label="上级公司编码" prop="parentCode">
        <el-input v-model="form.parentCode" placeholder="顶级公司不填" />
      </el-form-item>
      <el-form-item label="省" prop="province">
        <el-input v-model="form.province" placeholder="如 浙江省" />
      </el-form-item>
      <el-form-item label="市" prop="city">
        <el-input v-model="form.city" placeholder="如 杭州市" />
      </el-form-item>
      <el-form-item label="负责人" prop="manager">
        <el-input v-model="form.manager" placeholder="如 李明" />
      </el-form-item>
      <el-form-item label="联系电话" prop="phone">
        <el-input v-model="form.phone" placeholder="如 0571-88888888" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" @click="submit">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { pageCompany, registerCompany, updateCompany, deleteCompany, updateCompanyStatus } from '@/api/company'
import type { WaterCompany } from '@/types'

const list = ref<WaterCompany[]>([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ current: 1, size: 10, level: undefined as number | undefined })

const dialogVisible = ref(false)
const editingId = ref<string | null>(null)
const formRef = ref()
const formRules = {
  companyCode: [{ required: true, message: '公司编码不能为空', trigger: 'blur' }],
  companyName: [{ required: true, message: '公司名称不能为空', trigger: 'blur' }],
  companyLevel: [{ required: true, message: '请选择公司层级', trigger: 'change' }]
}
const form = reactive<WaterCompany>({
  companyCode: '',
  companyName: '',
  companyLevel: 2,
  parentCode: '',
  province: '',
  city: '',
  manager: '',
  phone: ''
})

function levelText(level: number) {
  return level === 1 ? '总公司' : level === 2 ? '二级' : '三级'
}

async function loadData() {
  loading.value = true
  try {
    const res = await pageCompany(query)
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
  editingId.value = null
  Object.assign(form, { companyCode: '', companyName: '', companyLevel: 2, parentCode: '', province: '', city: '', manager: '', phone: '' })
  dialogVisible.value = true
}

function openEdit(row: WaterCompany) {
  editingId.value = row.id ?? null
  Object.assign(form, row)
  dialogVisible.value = true
}

/** 启用/停用 */
async function handleToggleStatus(row: WaterCompany) {
  if (row.id === undefined) return
  const nextStatus = row.status === 1 ? 0 : 1
  const action = nextStatus === 1 ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(`确定${action}公司 ${row.companyName} 吗？`, '提示', { type: 'warning' })
  } catch {
    return // 用户取消
  }
  const res = await updateCompanyStatus(row.id, nextStatus)
  if (res.code === 200) {
    ElMessage.success(`${action}成功`)
    loadData()
  }
}

/** 删除 */
async function handleDelete(row: WaterCompany) {
  if (row.id === undefined) return
  try {
    await ElMessageBox.confirm(`确定删除公司 ${row.companyName} 吗？`, '提示', { type: 'warning' })
  } catch {
    return // 用户取消
  }
  const res = await deleteCompany(row.id)
  if (res.code === 200) {
    ElMessage.success('删除成功')
    loadData()
  }
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    const isEdit = editingId.value !== null
    const res = isEdit
      ? await updateCompany({ ...form, id: editingId.value! })
      : await registerCompany(form)
    if (res.code === 200) {
      ElMessage.success(isEdit ? '更新成功' : '登记成功')
      dialogVisible.value = false
      loadData()
    }
  })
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
