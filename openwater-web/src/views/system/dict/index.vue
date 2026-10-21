<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>字典管理</span>
        <!-- v-perms 码=V2__seed 35xx 段逐字（3511 字典新增 system:dict:create） -->
        <el-button v-perms="'system:dict:create'" type="primary" @click="openDialog">新增字典</el-button>
      </div>
    </template>

    <!-- 唯一读端点=GET /by-type/{type}（无全量列表）——按类型查询：
         类型下拉预置 V2 种子两类型且可输可创（DictSaveRequest.dictType 自由字符串，新类型即建即查） -->
    <el-form :inline="true">
      <el-form-item label="字典类型">
        <el-select
          v-model="query.type"
          filterable
          allow-create
          default-first-option
          placeholder="选择或输入字典类型"
          style="width: 200px"
          @change="onSearch"
        >
          <el-option v-for="t in seedTypes" :key="t" :label="t" :value="t" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" plain @click="onSearch">查询</el-button>
      </el-form-item>
    </el-form>

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="dictType" label="字典类型" width="150" />
      <el-table-column prop="label" label="标签" />
      <el-table-column prop="value" label="键值" />
      <el-table-column prop="sort" label="排序" width="70" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'info' : 'success'">{{ row.status === 0 ? '停用' : '启用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button v-perms="'system:dict:update'" size="small" type="primary" link @click="openDialog(row)">编辑</el-button>
          <el-button v-perms="'system:dict:delete'" size="small" type="danger" link @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-card>

  <!-- 表单字段对齐 DictSaveRequest(id,dictType,label,value,sort,status) 实码；
       dictType/label/value 必填（三列 NOT NULL，RoleServiceImpl 同款「不能为空」前置校验在 DictServiceImpl）；
       (dict_type,value) 查重由后端（R37），失败由拦截器统一提示 -->
  <el-dialog v-model="dialogVisible" :title="form.id ? '编辑字典' : '新增字典'" width="500px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="字典类型" prop="dictType">
        <el-select
          v-model="form.dictType"
          filterable
          allow-create
          default-first-option
          placeholder="选择或输入类型"
          style="width: 100%"
        >
          <el-option v-for="t in seedTypes" :key="t" :label="t" :value="t" />
        </el-select>
      </el-form-item>
      <el-form-item label="标签" prop="label">
        <el-input v-model="form.label" placeholder="必填，如 启用" />
      </el-form-item>
      <el-form-item label="键值" prop="value">
        <el-input v-model="form.value" placeholder="必填，如 1" />
      </el-form-item>
      <el-form-item label="排序" prop="sort">
        <el-input-number v-model="form.sort" :min="0" />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-switch v-model="form.status" :active-value="1" :inactive-value="0" inline-prompt active-text="启用" inactive-text="停用" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
// 备案（T4，事实源=DictAdminController/DictVO/DictSaveRequest/DictServiceImpl 实码取证）：
// 1. 列表=GET /system/dict/by-type/{type}（唯一读端点，无全量列表/分页——页面按类型查询，不挂分页）；
//    预置类型=V2 seed t_sys_dict 两类型 enable_status/menu_type，allow-create 支持新类型即建即查。
// 2. 更新部分语义：PUT 字段 null=不改、字符串空串=未提供（hasText 口径 M-3）——编辑态字段不可经 UI 置空（备案）。
// 3. v-perms 码值=V2__seed 35xx 段逐字（3511 create/3512 update/3513 delete）。
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listDictByType, createDict, updateDict, deleteDict, type DictVO, type DictSaveRequest } from '@/api/dict'

// V2__seed t_sys_dict 实存类型（预置下拉）
const seedTypes = ['enable_status', 'menu_type']

const list = ref<DictVO[]>([])
const loading = ref(false)
const query = reactive({ type: 'enable_status' })

const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref()
const formRules = {
  dictType: [{ required: true, message: '字典类型不能为空', trigger: 'change' }],
  label: [{ required: true, message: '字典标签不能为空', trigger: 'blur' }],
  value: [{ required: true, message: '字典值不能为空', trigger: 'blur' }]
}
const form = reactive<DictSaveRequest>({
  id: undefined,
  dictType: '',
  label: '',
  value: '',
  sort: 0,
  status: 1
})

async function loadData() {
  loading.value = true
  try {
    const res = await listDictByType(query.type)
    if (res.code === 200) {
      list.value = res.data || []
    }
  } finally {
    loading.value = false
  }
}

function onSearch() {
  loadData()
}

function openDialog(row?: DictVO) {
  Object.assign(form, {
    id: row?.id,
    dictType: row?.dictType ?? '',
    label: row?.label ?? '',
    value: row?.value ?? '',
    sort: row?.sort ?? 0,
    status: row?.status ?? 1
  })
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    saving.value = true
    try {
      const payload: DictSaveRequest = {
        id: form.id ?? undefined,
        dictType: form.dictType,
        label: form.label,
        value: form.value,
        sort: form.sort,
        status: form.status
      }
      const res = form.id ? await updateDict(payload) : await createDict(payload)
      if (res.code === 200) {
        ElMessage.success('保存成功')
        dialogVisible.value = false
        // 若新增/改动了类型，查询面板同步跟踪（保持可见性）
        query.type = payload.dictType
        loadData()
      }
    } catch {
      // 失败由拦截器统一提示
    } finally {
      saving.value = false
    }
  })
}

async function handleDelete(row: DictVO) {
  try {
    await ElMessageBox.confirm(`确定删除字典项「${row.label}」（${row.dictType}=${row.value}）吗？删除后不可恢复。`, '警告', { type: 'error' })
  } catch {
    return // 用户取消
  }
  try {
    const res = await deleteDict(row.id)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      loadData()
    }
  } catch {
    // 失败由拦截器统一提示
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
