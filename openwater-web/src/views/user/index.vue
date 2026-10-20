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

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="username" label="用户名" />
      <el-table-column prop="nickname" label="昵称" />
      <el-table-column prop="phone" label="手机号" />
      <el-table-column prop="companyCode" label="公司编码" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'info' : 'success'">{{ row.status === 0 ? '停用' : '启用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="170" />
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="handleResetPassword(row)">重置密码</el-button>
          <el-button link :type="row.status === 0 ? 'success' : 'warning'" @click="handleToggleStatus(row)">
            {{ row.status === 0 ? '启用' : '停用' }}
          </el-button>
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

  <el-dialog v-model="dialogVisible" title="新增用户" width="500px">
    <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
      <el-form-item label="用户名" prop="username">
        <el-input v-model="form.username" placeholder="登录账号" />
      </el-form-item>
      <el-form-item label="初始密码" prop="password">
        <el-input v-model="form.password" type="password" show-password placeholder="不少于 6 位" />
      </el-form-item>
      <el-form-item label="昵称" prop="nickname">
        <el-input v-model="form.nickname" placeholder="可空" />
      </el-form-item>
      <el-form-item label="手机号" prop="phone">
        <el-input v-model="form.phone" placeholder="可空" />
      </el-form-item>
      <el-form-item label="公司编码" prop="companyCode">
        <el-input v-model="form.companyCode" placeholder="可空，如 HQ001" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { pageUsers, saveUser, resetUserPassword, updateUserStatus } from '@/api/user'
import type { SysUserVO } from '@/api/user'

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
  ]
}
const form = reactive({ username: '', password: '', nickname: '', phone: '', companyCode: '' })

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
  Object.assign(form, { username: '', password: '', nickname: '', phone: '', companyCode: '' })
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

/** 重置密码为 123456 */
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

/** 停用/启用（停用自己时后端返回 500，拦截器统一提示） */
async function handleToggleStatus(row: SysUserVO) {
  const nextStatus = row.status === 0 ? 1 : 0
  const action = nextStatus === 1 ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(`确定${action}用户 ${row.username} 吗？`, '提示', { type: 'warning' })
  } catch {
    return // 用户取消
  }
  try {
    const res = await updateUserStatus(row.id, nextStatus)
    if (res.code === 200) {
      ElMessage.success(`${action}成功`)
      loadData()
    }
  } catch {
    // 失败（如不能停用自己）由拦截器统一提示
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
