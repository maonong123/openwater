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
          <!-- T5 决议（B-d）：编辑资料入口砍除——后端无 update-profile 端点（保存恒 404），
               页面改只读展示；资料变更 Phase ③ 若后端补端点再恢复 -->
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
              可通过页面右上角用户菜单的「修改密码」自助修改（P4-A1 恢复：后端 PUT /system/auth/password
              已落地，原 T5「请联系管理员」口径废止）；新密码长度不少于 6 位，修改成功后需重新登录。
            </el-descriptions-item>
            <el-descriptions-item label="资料可见性">
              昵称会显示在页面右上角的用户菜单中；手机号与邮箱仅用于系统内联系方式记录。
            </el-descriptions-item>
            <el-descriptions-item label="操作日志">
              密码重置等敏感操作会记录到「操作日志」，可在系统管理中追溯。
            </el-descriptions-item>
          </el-descriptions>
        </el-card>
      </el-col>
    </el-row>
    <!-- T5 决议（B-d）：编辑资料弹窗砍除——后端无 update-profile 端点（PUT /system/user/update-profile
         运行期恒 404，api/user.ts 占位已删），页面改只读展示（个人信息卡保留） -->
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { getCurrentUser } from '@/api/login'
import { useUserStore } from '@/store/user'

const userStore = useUserStore()
// A3 适配备案：profile 返回 roles[]（无 roleKey 单值）——取首个角色做展示映射；T5 复核保留
const firstRole = computed(() => (userStore.userInfo?.roles || [])[0] || '')
const userInfo = ref<any>({})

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

onMounted(load)
</script>

<style scoped>
.profile-container { padding: 16px; }
.avatar-area { display: flex; align-items: center; gap: 16px; }
.username { font-size: 18px; font-weight: 600; color: #303133; }
.sub { font-size: 13px; color: #909399; margin-top: 4px; }
</style>
