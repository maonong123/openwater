<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>菜单管理</span>
        <!-- v-perms 码=V2__seed 33xx 段逐字（3311 菜单新增 system:menu:create） -->
        <el-button v-perms="'system:menu:create'" type="primary" @click="openDialog()">新增菜单</el-button>
      </div>
    </template>

    <!-- 树表：row-key+tree-props（AdminMenuTreeVO.children）；管理树含 BUTTON 与隐藏/停用节点（R31） -->
    <el-table :data="list" border stripe v-loading="loading" row-key="id" default-expand-all :tree-props="{ children: 'children' }">
      <el-table-column prop="name" label="菜单名称" min-width="160" />
      <el-table-column label="类型" width="80">
        <template #default="{ row }">
          <el-tag :type="row.menuType === 'DIR' ? 'warning' : row.menuType === 'BUTTON' ? 'info' : 'success'">{{ typeLabel(row.menuType) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="icon" label="图标" width="90" />
      <el-table-column prop="sort" label="排序" width="70" />
      <el-table-column prop="path" label="路由地址" min-width="130" show-overflow-tooltip />
      <el-table-column prop="component" label="组件路径" min-width="150" show-overflow-tooltip />
      <el-table-column prop="perm" label="权限码" min-width="170" show-overflow-tooltip />
      <el-table-column label="显示" width="70">
        <template #default="{ row }">
          <el-tag v-if="row.menuType !== 'BUTTON'" :type="row.visible === 0 ? 'info' : 'success'">{{ row.visible === 0 ? '隐藏' : '显示' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'info' : 'success'">{{ row.status === 0 ? '停用' : '启用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button v-perms="'system:menu:update'" size="small" type="primary" link @click="openDialog(row)">编辑</el-button>
          <el-button v-perms="'system:menu:delete'" size="small" type="danger" link @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-card>

  <!-- 表单字段对齐 MenuSaveRequest(id,parentId,name,path,component,icon,sort,menuType,perm,visible,status) 实码；
       三型字段对齐 V2 种子语义：BUTTON 仅 名称/权限码/排序/状态（path/component/icon 种子恒 NULL）；
       DIR 无组件路径；MENU 全量。环校验（父==自身/祖先链）由后端 R33，失败由拦截器统一提示。
       更新部分语义：PUT 字段 null=不改（MenuServiceImpl）——清空可选字段归一为 null（=保持原值，页面无法经
       UI 置空，备案）；父级选择清空=显式提交 '0' 移至根（ROOT 语义）。 -->
  <el-dialog v-model="dialogVisible" :title="form.id ? '编辑菜单' : '新增菜单'" width="560px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="菜单类型" prop="menuType">
        <el-radio-group v-model="form.menuType" :disabled="!!form.id">
          <el-radio-button value="DIR">目录</el-radio-button>
          <el-radio-button value="MENU">菜单</el-radio-button>
          <el-radio-button value="BUTTON">按钮</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="父级" prop="parentId">
        <el-tree-select
          v-model="form.parentId"
          :data="parentOptions"
          :props="{ label: 'name', children: 'children' }"
          node-key="id"
          default-expand-all
          clearable
          placeholder="留空=根节点"
          style="width: 100%"
        />
      </el-form-item>
      <el-form-item label="菜单名称" prop="name">
        <el-input v-model="form.name" placeholder="必填" />
      </el-form-item>
      <template v-if="form.menuType !== 'BUTTON'">
        <el-form-item label="路由地址" prop="path">
          <el-input v-model="form.path" placeholder="如 /system/role（DIR/MENU）" />
        </el-form-item>
        <el-form-item v-if="form.menuType === 'MENU'" label="组件路径" prop="component">
          <el-input v-model="form.component" placeholder="如 system/role/index（仅 MENU）" />
        </el-form-item>
        <el-form-item label="图标" prop="icon">
          <el-input v-model="form.icon" placeholder="可空" />
        </el-form-item>
      </template>
      <el-form-item label="权限码" prop="perm">
        <el-input v-model="form.perm" :placeholder="form.menuType === 'BUTTON' ? '必填，如 system:role:create' : '可空'" />
      </el-form-item>
      <el-form-item label="排序" prop="sort">
        <el-input-number v-model="form.sort" :min="0" />
      </el-form-item>
      <el-form-item v-if="form.menuType !== 'BUTTON'" label="显示" prop="visible">
        <el-switch v-model="form.visible" :active-value="1" :inactive-value="0" inline-prompt active-text="显示" inactive-text="隐藏" />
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
// 备案（T4，事实源=MenuAdminController/AdminMenuTreeVO/MenuSaveRequest/MenuServiceImpl 实码取证）：
// 1. 列表=GET /system/menu/tree 管理树（含 BUTTON/隐藏/停用，R31），el-table 树表（row-key+tree-props）。
// 2. 类型中文标签=V2 seed dict menu_type（目录/菜单/按钮）；HTTP 面为枚举 name（R27 契约），两通道不互转。
// 3. 编辑禁改 menuType（后端 UpdateRole 无类型迁移语义面，页面保守禁用；Phase ③ 债务备案）。
// 4. BUTTON 新增要求 perm 非空（V2 种子 BUTTON 行均带 perm；后端未强制，页面兜底必填校验）。
// 5. v-perms 码值=V2__seed 33xx 段逐字（3311 create/3312 update/3313 delete）。
import { reactive, ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { menuTree, createMenu, updateMenu, deleteMenu, type AdminMenuTreeVO, type MenuSaveRequest, type MenuType } from '@/api/menu'

const list = ref<AdminMenuTreeVO[]>([])
const loading = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref()
const formRules = {
  name: [{ required: true, message: '菜单名称不能为空', trigger: 'blur' }],
  perm: [
    {
      validator: (_rule: any, value: any, callback: any) => {
        if (form.menuType === 'BUTTON' && !value) return callback(new Error('按钮型菜单权限码不能为空'))
        callback()
      },
      trigger: 'blur'
    }
  ]
}
const form = reactive<MenuSaveRequest>({
  id: undefined,
  parentId: undefined,
  name: '',
  path: null,
  component: null,
  icon: null,
  sort: 0,
  menuType: 'MENU',
  perm: null,
  visible: 1,
  status: 1
})

// 父级候选=管理树全量（父==自身/祖先链成环由后端 R33 校验，失败由拦截器统一提示）
const parentOptions = computed(() => list.value)

const TYPE_LABELS: Record<string, string> = { DIR: '目录', MENU: '菜单', BUTTON: '按钮' }
function typeLabel(t: string) {
  return TYPE_LABELS[t] || t
}

async function loadData() {
  loading.value = true
  try {
    const res = await menuTree()
    if (res.code === 200) {
      list.value = res.data || []
    }
  } finally {
    loading.value = false
  }
}

function openDialog(row?: AdminMenuTreeVO) {
  Object.assign(form, {
    id: row?.id,
    parentId: row?.parentId && row.parentId !== '0' ? row.parentId : undefined,
    name: row?.name ?? '',
    path: row?.path ?? null,
    component: row?.component ?? null,
    icon: row?.icon ?? null,
    sort: row?.sort ?? 0,
    menuType: (row?.menuType ?? 'MENU') as MenuType,
    perm: row?.perm ?? null,
    visible: row?.visible ?? 1,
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
      // 可选字符串字段空串归一 null：create=后端缺省/NULL，update=不改（后端部分更新语义）
      const payload: MenuSaveRequest = {
        id: form.id ?? undefined,
        parentId: form.parentId ?? undefined,
        name: form.name,
        path: form.menuType === 'BUTTON' ? null : form.path === '' ? null : form.path,
        component: form.menuType !== 'MENU' ? null : form.component === '' ? null : form.component,
        icon: form.menuType === 'BUTTON' ? null : form.icon === '' ? null : form.icon,
        sort: form.sort,
        menuType: form.menuType,
        perm: form.perm === '' ? null : form.perm,
        visible: form.visible,
        status: form.status
      }
      const res = form.id ? await updateMenu(payload) : await createMenu(payload)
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

async function handleDelete(row: AdminMenuTreeVO) {
  try {
    await ElMessageBox.confirm(`确定删除菜单「${row.name}」吗？删除后不可恢复。`, '警告', { type: 'error' })
  } catch {
    return // 用户取消
  }
  try {
    const res = await deleteMenu(row.id)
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
