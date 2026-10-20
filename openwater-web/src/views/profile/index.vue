<template>
  <div class="profile-container">
    <el-row :gutter="16">
      <el-col :span="10">
        <el-card>
          <template #header><span>个人信息</span></template>
          <div class="avatar-area">
            <el-avatar :size="72" style="background: #409eff; font-size: 28px">
              {{ (userInfo.username || '?').substring(0, 1).toUpperCase() }}
            </el-avatar>
            <div class="avatar-info">
              <div class="username">{{ userInfo.username }}</div>
              <div class="sub">{{ userInfo.nickname || '未设置昵称' }}</div>
            </div>
          </div>
          <el-descriptions :column="1" border style="margin-top: 16px">
            <el-descriptions-item label="用户ID">{{ userInfo.userId || '-' }}</el-descriptions-item>
            <el-descriptions-item label="用户名">{{ userInfo.username || '-' }}</el-descriptions-item>
            <el-descriptions-item label="昵称">{{ userInfo.nickname || '-' }}</el-descriptions-item>
            <el-descriptions-item label="手机号">{{ userInfo.phone || '-' }}</el-descriptions-item>
            <el-descriptions-item label="邮箱">{{ userInfo.email || '-' }}</el-descriptions-item>
            <el-descriptions-item label="所属公司">{{ userInfo.companyCode || '-' }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="userInfo.status === 1 ? 'success' : 'info'" size="small">
                {{ userInfo.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ userInfo.createTime || '-' }}</el-descriptions-item>
          </el-descriptions>
          <el-button type="primary" :icon="Edit" style="margin-top: 16px" @click="openEdit">编辑资料</el-button>
        </el-card>
      </el-col>

      <el-col :span="14">
        <el-card>
          <template #header><span>账号说明</span></template>
          <el-descriptions :column="1" border>
            <el-descriptions-item label="角色权限">
              <el-tag size="small">{{ firstRole === 'admin' ? '超级管理员' : firstRole === 'manager' ? '供水公司管理员' : firstRole === 'operator' ? '操作员' : (firstRole || '普通用户') }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="密码安全">
              密码支持在右上角用户菜单「修改密码」中自助更改，新密码长度不少于 6 位；连续输错 5 次将锁定 15 分钟。
            </el-descriptions-item>
            <el-descriptions-item label="资料可见性">
              昵称会显示在页面右上角的用户菜单中；手机号与邮箱仅用于系统内联系方式记录。
            </el-descriptions-item>
            <el-descriptions-item label="操作日志">
              修改资料与密码的操作均会记录到「操作日志」，可在系统管理中追溯。
            </el-descriptions-item>
          </el-descriptions>
        </el-card>
      </el-col>
    </el-row>

    <el-dialog v-model="editVisible" title="编辑资料" width="460px">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="80px">
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="显示在右上角用户菜单" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" placeholder="11 位手机号" maxlength="11" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" placeholder="name@example.com" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { Edit } from '@element-plus/icons-vue'
import { getCurrentUser } from '@/api/login'
import { updateUserProfile } from '@/api/user'
import { useUserStore } from '@/store/user'

const userStore = useUserStore()
// A3 适配备案：profile 返回 roles[]（无 roleKey 单值）——取首个角色做展示映射；Task 5 页面甄别复核
const firstRole = computed(() => (userStore.userInfo?.roles || [])[0] || '')
const userInfo = ref<any>({})
const editVisible = ref(false)
const saving = ref(false)
const formRef = ref()
const form = reactive({ nickname: '', phone: '', email: '' })
const formRules = {
  nickname: [{ required: true, message: '昵称不能为空', trigger: 'blur' }],
  phone: [{ pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
}

async function load() {
  try {
    const res = await getCurrentUser()
    if (res.code === 200 && res.data) {
      userInfo.value = res.data
    }
  } catch (e) {
    console.error('加载个人信息失败', e)
  }
}

function openEdit() {
  form.nickname = userInfo.value.nickname || ''
  form.phone = userInfo.value.phone || ''
  form.email = userInfo.value.email || ''
  editVisible.value = true
}

async function save() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    saving.value = true
    try {
      const res = await updateUserProfile({ ...form })
      if (res.code === 200) {
        ElMessage.success('资料更新成功')
        editVisible.value = false
        await load()
      }
    } finally {
      saving.value = false
    }
  })
}

onMounted(load)
</script>

<style scoped>
.profile-container { padding: 16px; }
.avatar-area { display: flex; align-items: center; gap: 16px; }
.username { font-size: 18px; font-weight: 600; color: #303133; }
.sub { font-size: 13px; color: #909399; margin-top: 4px; }
</style>
