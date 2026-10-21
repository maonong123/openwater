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
      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="handleResetPassword(row)">重置密码</el-button>
          <!-- T2 备案：旧「停用/启用」切换入口砍除——后端 UserAdminController 无 status/{id}/{status} 端点
               （实码仅 page/POST/PUT/DELETE/{id}/password 五端点），运行期 404；Phase ③ 债务，
               若需启停走 PUT /system/user 的 status 字段（partial patch 语义）。 -->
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
       nickname 必填（实码「昵称不能为空」，旧「可空」口径不再成立）。 -->
  <el-dialog v-model="dialogVisible" title="新增用户" width="500px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="用户名" prop="username">
        <el-input v-model="form.username" placeholder="登录账号" />
      </el-form-item>
      <el-form-item label="初始密码" prop="password">
        <el-input v-model="form.password" type="password" show-password placeholder="不少于 6 位" />
      </el-form-item>
      <el-form-item label="昵称" prop="nickname">
        <el-input v-model="form.nickname" placeholder="必填" />
      </el-form-item>
      <el-form-item label="手机号" prop="mobile">
        <el-input v-model="form.mobile" placeholder="可空" />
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
// 1. 状态停用/启用切换入口砍除：后端无 status 端点（UserAdminController 实码五端点），Phase ③ 债务（模板操作列备案注释）。
// 2. 表单/列字段对齐：phone→mobile、companyCode 砍除、deptId/nickname 必填化（数据源 GET /system/dept/tree）。
// 3. 重置密码维持旧单参签名（api/user.ts R35 备案：后端固定值重置语义，T2 裁定不改双参）。
// 4. updateUser/deleteUser 已在 api 层就绪（T1 A10 备案），编辑/删除入口本任务不建（Phase ③ 处置）。
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { pageUsers, saveUser, resetUserPassword, type SysUserVO } from '@/api/user'
import { deptTree, type DeptTreeNode } from '@/api/dept'

const list = ref<SysUserVO[]>([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ current: 1, size: 10, username: '' })

const dialogVisible = ref(false)
const saving = ref(false)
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
  username: '',
  password: '',
  nickname: '',
  mobile: '',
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
  Object.assign(form, { username: '', password: '', nickname: '', mobile: '', deptId: undefined })
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    saving.value = true
    try {
      const res = await saveUser({ ...form })
      if (res.code === 200) {
        ElMessage.success('新增用户成功')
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
