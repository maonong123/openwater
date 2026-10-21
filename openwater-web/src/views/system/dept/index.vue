<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>部门管理</span>
        <!-- v-perms 码=V2__seed 34xx 段逐字（3411 部门新增 system:dept:create） -->
        <el-button v-perms="'system:dept:create'" type="primary" @click="openDialog()">新增部门</el-button>
      </div>
    </template>

    <!-- 树表：row-key+tree-props（DeptTreeVO.children，R32 含停用部门——管理面需可见可改启停） -->
    <el-table :data="list" border stripe v-loading="loading" row-key="id" default-expand-all :tree-props="{ children: 'children' }">
      <el-table-column prop="name" label="部门名称" min-width="200" />
      <el-table-column prop="sort" label="排序" width="90" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'info' : 'success'">{{ row.status === 0 ? '停用' : '启用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button v-perms="'system:dept:update'" size="small" type="primary" link @click="openDialog(row)">编辑</el-button>
          <el-button v-perms="'system:dept:delete'" size="small" type="danger" link @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-card>

  <!-- 表单字段对齐 DeptSaveRequest(id,parentId,name,sort,status) 实码；name 必填（后端 NOT NULL 列）；
       父级选择清空=显式提交 '0' 移至根；父==自身/祖先链成环由后端 R33 校验，失败由拦截器统一提示 -->
  <el-dialog v-model="dialogVisible" :title="form.id ? '编辑部门' : '新增部门'" width="500px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="上级部门" prop="parentId">
        <el-tree-select
          v-model="form.parentId"
          :data="parentOptions"
          :props="{ label: 'name', children: 'children' }"
          node-key="id"
          default-expand-all
          clearable
          placeholder="留空=根节点（母组织层）"
          style="width: 100%"
        />
      </el-form-item>
      <el-form-item label="部门名称" prop="name">
        <el-input v-model="form.name" placeholder="必填" />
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
// 备案（T4，事实源=DeptAdminController/DeptTreeVO/DeptSaveRequest/DeptServiceImpl 实码取证）：
// 1. 列表=GET /system/dept/tree（R32 含停用部门），el-table 树表（row-key+tree-props）。
// 2. 更新部分语义：PUT 字段 null=不改（DeptServiceImpl）——编辑态父级留空=保持当前父级（预填现有父级），
//    清空选择=显式提交 '0' 移至根；用户页面无「子部门移至根之外不可清空」歧义。
// 3. v-perms 码值=V2__seed 34xx 段逐字（3411 create/3412 update/3413 delete）。
import { reactive, ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deptTree, createDept, updateDept, deleteDept, type DeptTreeNode, type DeptSaveRequest } from '@/api/dept'

const list = ref<DeptTreeNode[]>([])
const loading = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref()
const formRules = {
  name: [{ required: true, message: '部门名称不能为空', trigger: 'blur' }]
}
const form = reactive<DeptSaveRequest>({
  id: undefined,
  parentId: undefined,
  name: '',
  sort: 0,
  status: 1
})

// 父级候选=部门树全量（父==自身/祖先链成环由后端 R33 校验，失败由拦截器统一提示）
const parentOptions = computed(() => list.value)

async function loadData() {
  loading.value = true
  try {
    const res = await deptTree()
    if (res.code === 200) {
      list.value = res.data || []
    }
  } finally {
    loading.value = false
  }
}

function openDialog(row?: DeptTreeNode) {
  Object.assign(form, {
    id: row?.id,
    parentId: row?.parentId && row.parentId !== '0' ? row.parentId : undefined,
    name: row?.name ?? '',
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
      const payload: DeptSaveRequest = {
        id: form.id ?? undefined,
        parentId: form.parentId ?? undefined,
        name: form.name,
        sort: form.sort,
        status: form.status
      }
      const res = form.id ? await updateDept(payload) : await createDept(payload)
      if (res.code === 200) {
        ElMessage.success('保存成功')
        dialogVisible.value = false
        loadData()
      }
    } catch {
      // 失败由拦截器统一提示
    } finally {
      saving.value = false
    }
  })
}

async function handleDelete(row: DeptTreeNode) {
  try {
    await ElMessageBox.confirm(`确定删除部门「${row.name}」吗？删除后不可恢复。`, '警告', { type: 'error' })
  } catch {
    return // 用户取消
  }
  try {
    const res = await deleteDept(row.id)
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
