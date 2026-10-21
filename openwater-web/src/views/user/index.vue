<template>
  <el-card>
    <template #header>
      <div class="card-header">
        <span>用户管理</span>
        <el-button type="primary" @click="openDialog">新增用户</el-button>
      </div>
    </template>

    <el-form :inline="true" :model="query">
      <el-form-item label="用户名">
        <el-input
          v-model="query.username"
          placeholder="按用户名筛选"
          clearable
          style="width: 180px"
          @keyup.enter="onSearch"
          @clear="onSearch"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" plain @click="onSearch">查询</el-button>
      </el-form-item>
    </el-form>

    <!-- T2 适配：列对齐 UserVO(id,deptId,username,nickname,mobile,email,status,createTime) 实发真值——
         旧 phone 列改绑 mobile（后端无 phone 字段，旧列恒空）；companyCode 列砍除（用户域 UserVO 无该字段，
         companyCode 属业务域非用户属性）。 -->
    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="username" label="用户名" />
      <el-table-column prop="nickname" label="昵称" />
      <el-table-column prop="mobile" label="手机号" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'info' : 'success'">{{ row.status === 0 ? '停用' : '启用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="170" />
      <el-table-column label="操作" width="270" fixed="right">
        <template #default="{ row }">
          <!-- T5（B2-4）：编辑入口补建（弹窗预填→PUT /system/user；password 不回显）；
               码=V2 BUTTON 3112「用户编辑」system:user:update 逐字 -->
          <el-button v-perms="'system:user:update'" link type="primary" @click="openEdit(row)">编辑</el-button>
          <!-- T5（B2-4）：启停入口补建——UserUpdateRequest 含 status 字段（实码取证），走 PUT /system/user
               partial patch（仅传 id+status，其余 null=保持原值）；「不能停用自己」由后端守卫提示 -->
          <el-button v-perms="'system:user:update'" link :type="row.status === 0 ? 'success' : 'warning'" @click="handleToggleStatus(row)">
            {{ row.status === 0 ? '启用' : '停用' }}
          </el-button>
          <!-- T5：重置密码补挂 v-perms（V2 BUTTON 3114「重置密码」system:user:resetPassword 逐字，R-W4 同款） -->
          <el-button v-perms="'system:user:resetPassword'" link type="primary" @click="handleResetPassword(row)">重置密码</el-button>
          <!-- T5（B2-4）：删除入口补建（confirm try/catch→DELETE /system/user/{id}；码=V2 3113「用户删除」逐字） -->
          <el-button v-perms="'system:user:delete'" link type="danger" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="query.current"
      v-model:page-size="query.size"
      :total="total"
      :page-sizes="[10, 20, 50]"
      layout="total, sizes, prev, pager, next, jumper"
      @current-change="handlePageChange"
      @size-change="loadData"
      style="margin-top: 16px"
    />
  </el-card>

  <!-- T2 适配：表单字段对齐 UserSaveRequest(deptId,username,password,nickname,mobile,email,status) 实码——
       phone→mobile 改名、companyCode 砍除（后端 record 无该字段，提交被静默丢弃）、
       deptId 必填（UserServiceImpl.create 实码「部门不能为空」，四列 NOT NULL 面）、
       nickname 必填（实码「昵称不能为空」，旧「可空」口径不再成立）。
       T5（B2-4）：弹窗双态复用——新增（POST）/编辑（PUT update，password 字段不回显不提交）；
       邮箱字段补建（UserSaveRequest/UserUpdateRequest 均含 email 实码）。 -->
  <el-dialog v-model="dialogVisible" :title="editing ? '编辑用户' : '新增用户'" width="500px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="用户名" prop="username">
        <el-input v-model="form.username" placeholder="登录账号" />
      </el-form-item>
      <el-form-item v-if="!editing" label="初始密码" prop="password">
        <el-input v-model="form.password" type="password" show-password placeholder="不少于 6 位" />
      </el-form-item>
      <el-form-item label="昵称" prop="nickname">
        <el-input v-model="form.nickname" placeholder="必填" />
      </el-form-item>
      <el-form-item label="手机号" prop="mobile">
        <el-input v-model="form.mobile" placeholder="可空" />
      </el-form-item>
      <el-form-item label="邮箱" prop="email">
        <el-input v-model="form.email" placeholder="可空" />
      </el-form-item>
      <el-form-item label="所属部门" prop="deptId">
        <el-tree-select
          v-model="form.deptId"
          :data="deptOptions"
          :props="{ label: 'name', children: 'children' }"
          node-key="id"
          default-expand-all
          placeholder="请选择部门"
          style="width: 100%"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
// T2 适配备案（user 页，事实源=UserAdminController/UserVO/UserSaveRequest/UserServiceImpl 实码取证）：
// 1. 表单/列字段对齐：phone→mobile、companyCode 砍除、deptId/nickname 必填化（数据源 GET /system/dept/tree）。
// 2. 重置密码维持旧单参签名（api/user.ts R35 备案：后端固定值重置语义，T2 裁定不改双参）。
// 3. T5（B2-4）：编辑/删除/启停入口补建——updateUser(PUT)/deleteUser(DELETE) api 层已在位（A10 备案）；
//    启停经 PUT update 的 status 字段（UserUpdateRequest 实码含 status，partial patch 语义），
//    旧 status/{id}/{status} 死端点占位（api/user.ts）随本实现删除；v-perms 码=V2 3112/3113/3114 逐字。
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { pageUsers, saveUser, updateUser, deleteUser, resetUserPassword, type SysUserVO } from '@/api/user'
import { deptTree, type DeptTreeNode } from '@/api/dept'

const list = ref<SysUserVO[]>([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ current: 1, size: 10, username: '' })

const dialogVisible = ref(false)
const saving = ref(false)
const editing = ref(false) // T5（B2-4）：弹窗双态——false 新增(POST)/true 编辑(PUT update)
const formRef = ref()
const formRules = {
  username: [{ required: true, message: '用户名不能为空', trigger: 'blur' }],
  password: [
    { required: true, message: '密码不能为空', trigger: 'blur' },
    { min: 6, message: '密码不能少于 6 位', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '昵称不能为空', trigger: 'blur' }],
  deptId: [{ required: true, message: '部门不能为空', trigger: 'change' }]
}
const form = reactive({
  id: undefined as string | undefined,
  username: '',
  password: '',
  nickname: '',
  mobile: '',
  email: '',
  deptId: undefined as string | undefined
})

// 部门树（deptId 必填数据源；拉取失败由拦截器统一提示，空态下表单校验兜底必填）
const deptOptions = ref<DeptTreeNode[]>([])
async function loadDepts() {
  try {
    const res = await deptTree()
    if (res.code === 200) deptOptions.value = res.data || []
  } catch {
    // 失败由拦截器统一提示
  }
}

async function loadData() {
  loading.value = true
  try {
    const res = await pageUsers(query)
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

function onSearch() {
  query.current = 1
  loadData()
}

function openDialog() {
  editing.value = false
  Object.assign(form, { id: undefined, username: '', password: '', nickname: '', mobile: '', email: '', deptId: undefined })
  dialogVisible.value = true
}

/** T5（B2-4）：编辑弹窗预填（UserUpdateRequest(id,deptId,username,nickname,mobile,email,status) 可编辑面；
 * password 不回显——出口 VO 本就无 password 字段，UserVO 实码） */
function openEdit(row: SysUserVO) {
  editing.value = true
  Object.assign(form, {
    id: row.id,
    username: row.username,
    password: '',
    nickname: row.nickname || '',
    mobile: row.mobile || '',
    email: row.email || '',
    deptId: row.deptId === null || row.deptId === undefined ? undefined : String(row.deptId)
  })
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    saving.value = true
    try {
      // T5（B2-4）：编辑态走 PUT /system/user（partial patch；password 不提交，status 走操作列启停不经弹窗）
      // T6（B2-6 顺带，评审 P2）：mobile/email 空串归 null（M-3 同口径，对齐 role 页 remark 归一款——
      // partial patch null=保持原值，空串直发会写空串入列）
      const payload = editing.value
        ? { id: form.id, deptId: form.deptId, username: form.username, nickname: form.nickname, mobile: form.mobile === '' ? null : form.mobile, email: form.email === '' ? null : form.email }
        : { deptId: form.deptId, username: form.username, password: form.password, nickname: form.nickname, mobile: form.mobile === '' ? null : form.mobile, email: form.email === '' ? null : form.email }
      const res = editing.value ? await updateUser(payload) : await saveUser(payload)
      if (res.code === 200) {
        ElMessage.success(editing.value ? '更新成功' : '新增用户成功')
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

/** T5（B2-4）：启停——PUT /system/user 仅传 id+status（partial patch：null=保持原值，UserServiceImpl.update 实码） */
async function handleToggleStatus(row: SysUserVO) {
  const next = row.status === 0 ? 1 : 0
  try {
    await ElMessageBox.confirm(`确定${next === 1 ? '启用' : '停用'}用户 ${row.username} 吗？`, '提示', { type: 'warning' })
  } catch { return /* 用户取消 */ }
  try {
    const res = await updateUser({ id: row.id, status: next })
    if (res.code === 200) {
      ElMessage.success(next === 1 ? '已启用' : '已停用')
      loadData()
    }
  } catch { /* 失败由拦截器统一提示（含后端「不能停用自己」守卫文案） */ }
}

/** T5（B2-4）：删除——confirm try/catch→DELETE /system/user/{id}（逻辑删除；「不能删除自己」后端守卫提示） */
async function handleDelete(row: SysUserVO) {
  try {
    await ElMessageBox.confirm(`确定删除用户 ${row.username} 吗？`, '提示', { type: 'warning' })
  } catch { return /* 用户取消 */ }
  try {
    const res = await deleteUser(row.id)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      loadData()
    }
  } catch { /* 失败由拦截器统一提示 */ }
}

/** 重置密码为 123456（R35：后端管理员重置固定值语义） */
async function handleResetPassword(row: SysUserVO) {
  try {
    await ElMessageBox.confirm(`确定将用户 ${row.username} 的密码重置为 123456 吗？`, '提示', { type: 'warning' })
  } catch {
    return // 用户取消
  }
  try {
    const res = await resetUserPassword(row.id)
    if (res.code === 200) {
      ElMessage.success('密码重置成功')
    }
  } catch {
    // 失败由拦截器统一提示
  }
}

onMounted(() => {
  loadData()
  loadDepts()
})
</script>

<style scoped>
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
</style>
