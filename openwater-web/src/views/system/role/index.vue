<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>角色管理</span>
        <!-- v-perms 码=V2__seed 32xx 段逐字（3211 角色新增 system:role:create） -->
        <el-button v-perms="'system:role:create'" type="primary" @click="openDialog">新增角色</el-button>
      </div>
    </template>

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="name" label="角色名称" />
      <el-table-column prop="code" label="角色编码" width="150" />
      <el-table-column prop="remark" label="备注" show-overflow-tooltip />
      <el-table-column prop="sort" label="排序" width="70" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'info' : 'success'">{{ row.status === 0 ? '停用' : '启用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button v-perms="'system:role:update'" size="small" type="primary" link @click="openDialog(row)">编辑</el-button>
          <el-button v-perms="'system:role:update'" size="small" type="warning" link @click="openAssign(row)">授权菜单</el-button>
          <el-button v-perms="'system:role:delete'" size="small" type="danger" link @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-card>

  <!-- 表单字段对齐 RoleSaveRequest(id,name,code,remark,sort,status) 实码；
       name/code 必填（RoleServiceImpl「角色名称/编码不能为空」前置校验）；admin 角色保护由后端实现
       （ADMIN_UPDATE_GUARD：停用/改码 400），前端不另设特判，失败由拦截器统一提示 -->
  <el-dialog v-model="dialogVisible" :title="form.id ? '编辑角色' : '新增角色'" width="500px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="角色名称" prop="name">
        <el-input v-model="form.name" placeholder="必填" />
      </el-form-item>
      <el-form-item label="角色编码" prop="code">
        <el-input v-model="form.code" placeholder="必填，如 operator" />
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input v-model="form.remark" type="textarea" placeholder="可空" />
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
      <el-button type="primary" :loading="saving" @click="submit">确定</el-button>
    </template>
  </el-dialog>

  <!-- 授权菜单弹窗（T4 备案）：后端无「角色已授权 menuIds」读端点（RoleService 仅 assignMenus 写面）
       → 弹窗不回显现状；提交=全量覆盖保存，未勾选即提交=清空该角色全部授权（menuIds 空/Null 同语义），
       el-alert 常开警示；权限码挂 system:role:update（V2 seed 无 assign 独立码，controller javadoc 同口径） -->
  <el-dialog v-model="assignVisible" title="授权菜单" width="480px">
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="已回显该角色当前授权（P4-A4 读端点）；提交=全量覆盖保存，未勾选即提交=清空该角色全部授权。"
      style="margin-bottom: 12px"
    />
    <el-tree
      ref="assignTreeRef"
      :data="menuNodes"
      node-key="id"
      show-checkbox
      default-expand-all
      :props="{ label: 'name', children: 'children' }"
    />
    <template #footer>
      <el-button @click="assignVisible = false">取消</el-button>
      <el-button type="primary" :loading="assigning" @click="submitAssign">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
// 备案（T4，事实源=RoleAdminController/RoleVO/RoleSaveRequest/RoleServiceImpl 实码取证）：
// 1. 列表=GET /system/role/list 全量含停用（后端无分页端点，页面不挂分页——对齐实码）。
// 2. 表单字段对齐 RoleSaveRequest 六字段；name/code 必填（后端前置校验实码）。
// 3. 授权菜单接 PUT /role/{id}/menus + GET /role/{id}/menus（P4-A4 回显收口：弹窗打开时
//    setCheckedKeys 回显；提交键=checked+halfChecked 并集（父节点半选一并携带，保证 DIR/MENU 链完整，BUTTON 节点可勾））。
// 4. v-perms 码值=V2__seed 32xx 段逐字（3211 create/3212 update/3213 delete）。
import { reactive, ref, nextTick, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listRoles, createRole, updateRole, deleteRole, assignRoleMenus, getRoleMenus, type RoleVO, type RoleSaveRequest } from '@/api/role'
import { menuTree, type AdminMenuTreeVO } from '@/api/menu'

const list = ref<RoleVO[]>([])
const loading = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref()
const formRules = {
  name: [{ required: true, message: '角色名称不能为空', trigger: 'blur' }],
  code: [{ required: true, message: '角色编码不能为空', trigger: 'blur' }]
}
const form = reactive<RoleSaveRequest>({
  id: undefined,
  name: '',
  code: '',
  remark: null,
  sort: 0,
  status: 1
})

// 授权菜单弹窗状态
const assignVisible = ref(false)
const assigning = ref(false)
const assignTreeRef = ref()
const assignTarget = ref<RoleVO | null>(null)
const menuNodes = ref<AdminMenuTreeVO[]>([])

async function loadData() {
  loading.value = true
  try {
    const res = await listRoles()
    if (res.code === 200) {
      list.value = res.data || []
    }
  } finally {
    loading.value = false
  }
}

async function loadMenuTree() {
  try {
    const res = await menuTree()
    if (res.code === 200) menuNodes.value = res.data || []
  } catch {
    // 失败由拦截器统一提示（授权弹窗空态下勾选树不可用）
  }
}

function openDialog(row?: RoleVO) {
  Object.assign(form, {
    id: row?.id,
    name: row?.name ?? '',
    code: row?.code ?? '',
    remark: row?.remark ?? null,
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
      // 空 remark 归一为 null（后端字段 null=不改/缺省语义，禁空串写 NOT NULL 列 M-3 同口径）
      const payload: RoleSaveRequest = {
        id: form.id ?? undefined,
        name: form.name,
        code: form.code,
        remark: form.remark === '' ? null : form.remark,
        sort: form.sort,
        status: form.status
      }
      const res = form.id ? await updateRole(payload) : await createRole(payload)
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

/** 删除（confirm try/catch 规范款；逻辑删除，role_menu/user_role 关联行保留——R36） */
async function handleDelete(row: RoleVO) {
  try {
    await ElMessageBox.confirm(`确定删除角色「${row.name}」（${row.code}）吗？`, '警告', { type: 'error' })
  } catch {
    return // 用户取消
  }
  try {
    const res = await deleteRole(row.id)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      loadData()
    }
  } catch {
    // 失败由拦截器统一提示
  }
}

// P4-A4：弹窗打开时回显该角色当前授权（setCheckedKeys）
async function openAssign(row: RoleVO) {
  assignTarget.value = row
  assignVisible.value = true
  try {
    const res = await getRoleMenus(row.id)
    if (res.code === 200) {
      // 等弹窗 DOM 渲染后再勾选（nextTick）；叶子键 setCheckedKeys 即可勾起父链半选态
      nextTick(() => {
        assignTreeRef.value?.setCheckedKeys((res.data || []).map(Number))
      })
    }
  } catch {
    // 失败由拦截器统一提示；不阻断弹窗
  }
}

async function submitAssign() {
  const tree = assignTreeRef.value
  if (!tree || !assignTarget.value) return
  const checked = tree.getCheckedKeys() as string[]
  const half = tree.getHalfCheckedKeys() as string[]
  const keys = [...checked, ...half]
  if (keys.length === 0) {
    try {
      await ElMessageBox.confirm('未勾选任何菜单，提交将清空该角色全部授权。确定继续？', '提示', { type: 'warning' })
    } catch {
      return // 用户取消
    }
  }
  assigning.value = true
  try {
    const res = await assignRoleMenus(assignTarget.value.id, keys)
    if (res.code === 200) {
      ElMessage.success('授权成功')
      assignVisible.value = false
    }
  } catch {
    // 失败由拦截器统一提示
  } finally {
    assigning.value = false
  }
}

onMounted(() => {
  loadData()
  loadMenuTree()
})
</script>

<style scoped>
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
</style>
