<template>
  <el-container class="layout-container">
    <el-aside :width="isCollapse ? '64px' : '210px'" class="layout-aside">
      <!-- 品牌区 -->
      <div class="brand-area">
        <div class="brand-logo">水</div>
        <span v-show="!isCollapse" class="brand-name">水务数据整合平台</span>
      </div>

      <el-scrollbar class="menu-scrollbar">
        <el-menu
          :default-active="activeMenu"
          :collapse="isCollapse"
          :collapse-transition="false"
          router
          background-color="transparent"
          text-color="#a3b1c2"
          active-text-color="#ffffff"
        >
          <el-menu-item-group title="总览">
            <el-menu-item index="/workbench">
              <el-icon><Operation /></el-icon>
              <template #title>工作台</template>
            </el-menu-item>
            <el-menu-item index="/dashboard">
              <el-icon><HomeFilled /></el-icon>
              <template #title>首页</template>
            </el-menu-item>
            <el-menu-item index="/alarm">
              <el-icon><Bell /></el-icon>
              <template #title>报警中心</template>
            </el-menu-item>
          </el-menu-item-group>
          <el-menu-item-group title="业务管理">
            <el-menu-item index="/price">
              <el-icon><PriceTag /></el-icon>
              <template #title>水价管理</template>
            </el-menu-item>
            <el-menu-item index="/company">
              <el-icon><OfficeBuilding /></el-icon>
              <template #title>供水公司</template>
            </el-menu-item>
            <el-menu-item index="/customer">
              <el-icon><UserFilled /></el-icon>
              <template #title>客户档案</template>
            </el-menu-item>
            <el-menu-item index="/data-access">
              <el-icon><Connection /></el-icon>
              <template #title>数据接入</template>
            </el-menu-item>
            <el-menu-item index="/meter">
              <el-icon><Odometer /></el-icon>
              <template #title>抄表管理</template>
            </el-menu-item>
            <el-menu-item index="/meterinfo">
              <el-icon><Stopwatch /></el-icon>
              <template #title>表务管理</template>
            </el-menu-item>
            <el-menu-item index="/inspection">
              <el-icon><MapLocation /></el-icon>
              <template #title>巡检管理</template>
            </el-menu-item>
            <el-menu-item index="/workorder">
              <el-icon><Suitcase /></el-icon>
              <template #title>工单管理</template>
            </el-menu-item>
            <el-menu-item index="/billing">
              <el-icon><Document /></el-icon>
              <template #title>账单管理</template>
            </el-menu-item>
            <el-menu-item index="/urge">
              <el-icon><BellFilled /></el-icon>
              <template #title>欠费催缴</template>
            </el-menu-item>
            <el-menu-item index="/payment">
              <el-icon><Money /></el-icon>
              <template #title>支付管理</template>
            </el-menu-item>
            <el-menu-item index="/iccard">
              <el-icon><CreditCard /></el-icon>
              <template #title>IC卡管理</template>
            </el-menu-item>
            <el-menu-item index="/reconcile">
              <el-icon><Tickets /></el-icon>
              <template #title>对账管理</template>
            </el-menu-item>
          </el-menu-item-group>
          <el-menu-item-group title="统计分析">
            <el-menu-item index="/report">
              <el-icon><TrendCharts /></el-icon>
              <template #title>报表中心</template>
            </el-menu-item>
          </el-menu-item-group>
          <el-menu-item-group title="系统管理">
            <el-menu-item v-if="isAdmin" index="/user">
              <el-icon><Setting /></el-icon>
              <template #title>用户管理</template>
            </el-menu-item>
            <el-menu-item v-if="isAdmin" index="/system">
              <el-icon><Monitor /></el-icon>
              <template #title>系统监控</template>
            </el-menu-item>
            <el-menu-item index="/log">
              <el-icon><Clock /></el-icon>
              <template #title>操作日志</template>
            </el-menu-item>
          </el-menu-item-group>
        </el-menu>
      </el-scrollbar>
    </el-aside>

    <el-container class="layout-body">
      <el-header class="layout-header" :style="{ height: '56px' }">
        <div class="header-left">
          <el-icon class="collapse-btn" @click="isCollapse = !isCollapse">
            <Expand v-if="isCollapse" />
            <Fold v-else />
          </el-icon>
          <el-breadcrumb separator="/">
            <el-breadcrumb-item
              v-for="item in breadcrumbs"
              :key="item.path"
              :to="item.path"
            >{{ item.title }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="header-right">
          <el-tooltip content="数据大屏" placement="top">
            <el-icon class="header-icon" @click="router.push('/bigscreen')">
              <DataLine />
            </el-icon>
          </el-tooltip>
          <el-tooltip content="全屏切换" placement="top">
            <el-icon class="header-icon" @click="toggleFullscreen">
              <FullScreen />
            </el-icon>
          </el-tooltip>

          <!-- 通知中心：报警 + 公告 -->
          <el-popover placement="bottom-end" :width="360" trigger="click" @show="loadNotices">
            <template #reference>
              <span class="bell-wrap">
                <el-icon class="header-icon"><Bell /></el-icon>
                <span v-if="alarmTotal > 0" class="bell-badge">{{ alarmTotal > 99 ? '99+' : alarmTotal }}</span>
              </span>
            </template>
            <div class="notice-panel">
              <div class="notice-head">
                <span>未处理报警</span>
                <el-tag :type="alarmTotal > 0 ? 'danger' : 'success'" size="small" @click="router.push('/alarm')" style="cursor: pointer">
                  {{ alarmTotal }} 条，去处理
                </el-tag>
              </div>
              <div class="notice-section-title">
                最近公告
                <el-button v-if="isAdmin" link type="primary" size="small" @click="publishVisible = true">发布公告</el-button>
              </div>
              <div v-if="notices.length === 0" class="notice-empty">暂无公告</div>
              <div v-for="n in notices" :key="n.id" class="notice-item">
                <div class="notice-title">
                  <el-tag size="small" :type="n.noticeType === 1 ? 'warning' : 'primary'" effect="plain">
                    {{ n.noticeType === 1 ? '通知' : '公告' }}
                  </el-tag>
                  {{ n.title }}
                  <el-icon
                    v-if="isAdmin"
                    class="notice-del"
                    title="删除"
                    @click.stop="removeNotice(n)"
                  ><Close /></el-icon>
                </div>
                <div class="notice-content">{{ n.content }}</div>
                <div class="notice-meta">{{ (n.publisher || '') }} · {{ (n.createTime || '').replace('T', ' ').slice(0, 16) }}</div>
              </div>
            </div>
          </el-popover>

          <el-dropdown @command="handleCommand">
            <span class="user-info">
              <el-avatar :size="28" style="background: var(--el-color-primary); font-size: 13px">
                {{ (userStore.userInfo?.username || '未').substring(0, 1).toUpperCase() }}
              </el-avatar>
              <span class="user-name">{{ userStore.userInfo?.nickname || userStore.userInfo?.username || '未登录' }}</span>
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile" :icon="User">个人信息</el-dropdown-item>
                <el-dropdown-item command="password" :icon="Lock">修改密码</el-dropdown-item>
                <el-dropdown-item command="logout" :icon="SwitchButton" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="layout-main">
        <Suspense>
          <router-view v-slot="{ Component }">
            <transition name="fade-slide" mode="out-in">
              <component :is="Component" :key="route.fullPath" />
            </transition>
          </router-view>
          <template #fallback>
            <div class="route-loading"><el-icon class="is-loading"><Loading /></el-icon>页面加载中</div>
          </template>
        </Suspense>
      </el-main>
    </el-container>

    <!-- 发布公告弹窗（仅管理员） -->
    <el-dialog v-model="publishVisible" title="发布公告" width="480px">
      <el-form ref="noticeFormRef" :model="noticeForm" :rules="noticeRules" label-width="70px">
        <el-form-item label="类型">
          <el-radio-group v-model="noticeForm.noticeType">
            <el-radio :value="0">公告</el-radio>
            <el-radio :value="1">通知</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="标题" prop="title">
          <el-input v-model="noticeForm.title" placeholder="公告标题" maxlength="60" />
        </el-form-item>
        <el-form-item label="内容" prop="content">
          <el-input v-model="noticeForm.content" type="textarea" :rows="4" placeholder="公告内容" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="publishVisible = false">取消</el-button>
        <el-button type="primary" :loading="publishing" @click="submitNotice">发布</el-button>
      </template>
    </el-dialog>

    <!-- 修改密码弹窗 -->
    <el-dialog v-model="pwdDialogVisible" title="修改密码" width="440px">
      <el-form ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-width="100px">
        <el-form-item label="原密码" prop="oldPassword">
          <el-input v-model="pwdForm.oldPassword" type="password" show-password placeholder="请输入原密码" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="不少于 6 位" />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input v-model="pwdForm.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleChangePassword">确认修改</el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/store/user'
import { ElMessage, ElMessageBox } from 'element-plus'
import { User, Lock, SwitchButton, Close, Loading } from '@element-plus/icons-vue'
import { changePassword } from '@/api/user'
import { alarmStats } from '@/api/alarm'
import { latestNotices, saveNotice, deleteNotice, type Notice } from '@/api/notice'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const isCollapse = ref(false)
const activeMenu = computed(() => route.path)

/* ---------- 通知中心 ---------- */
const alarmTotal = ref(0)
const notices = ref<Notice[]>([])
const publishVisible = ref(false)
const publishing = ref(false)
const noticeFormRef = ref()
const noticeForm = reactive<Notice>({ title: '', content: '', noticeType: 0 })
const noticeRules = {
  title: [{ required: true, message: '标题不能为空', trigger: 'blur' }],
  content: [{ required: true, message: '内容不能为空', trigger: 'blur' }]
}
const isAdmin = computed(() => userStore.userInfo?.roleKey === 'admin')

let noticeTimer: number | undefined
async function loadNotices() {
  try {
    const [alarmRes, noticeRes] = await Promise.all([alarmStats(), latestNotices(5)])
    if (alarmRes.code === 200 && alarmRes.data) {
      alarmTotal.value = Number(alarmRes.data.total || 0)
    }
    if (noticeRes.code === 200 && noticeRes.data) {
      notices.value = noticeRes.data
    }
  } catch { /* 静默失败，不打扰用户 */ }
}

async function submitNotice() {
  if (!noticeFormRef.value) return
  await noticeFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    publishing.value = true
    try {
      const res = await saveNotice({ ...noticeForm })
      if (res.code === 200) {
        ElMessage.success('发布成功')
        publishVisible.value = false
        Object.assign(noticeForm, { title: '', content: '', noticeType: 0 })
        loadNotices()
      }
    } finally {
      publishing.value = false
    }
  })
}

async function removeNotice(n: Notice) {
  try {
    await ElMessageBox.confirm(`确定删除公告「${n.title}」？`, '提示', { type: 'warning' })
    const res = await deleteNotice(n.id!)
    if (res.code === 200) {
      ElMessage.success('已删除')
      loadNotices()
    }
  } catch { /* 用户取消 */ }
}

/** 面包屑：取路由匹配链上有标题的节点（跳过根路由） */
const breadcrumbs = computed(() =>
  route.matched
    .filter(r => r.meta?.title && r.path !== '/')
    .map(r => ({ path: r.path, title: r.meta.title as string }))
)

const isFullscreen = ref(false)
function toggleFullscreen() {
  if (!document.fullscreenElement) {
    document.documentElement.requestFullscreen().then(() => { isFullscreen.value = true }).catch(() => {})
  } else {
    document.exitFullscreen().then(() => { isFullscreen.value = false }).catch(() => {})
  }
}

const pwdDialogVisible = ref(false)
const pwdFormRef = ref()
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const pwdRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, message: '新密码不能少于 6 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule: any, value: any, callback: any) => {
        if (value !== pwdForm.newPassword) callback(new Error('两次输入的新密码不一致'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

function openPwdDialog() {
  Object.assign(pwdForm, { oldPassword: '', newPassword: '', confirmPassword: '' })
  pwdDialogVisible.value = true
}

async function handleChangePassword() {
  if (!pwdFormRef.value) return
  await pwdFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    try {
      const res = await changePassword({ oldPassword: pwdForm.oldPassword, newPassword: pwdForm.newPassword })
      if (res.code === 200) {
        ElMessage.success('密码已修改，请重新登录')
        pwdDialogVisible.value = false
        await userStore.logout()
        router.push('/login')
      }
    } catch {
      // 失败由拦截器统一提示，弹窗保持打开
    }
  })
}

async function handleCommand(cmd: string) {
  if (cmd === 'logout') {
    await ElMessageBox.confirm('确定退出登录吗？', '提示', { type: 'warning' }).catch(() => {})
    await userStore.logout()
    router.push('/login')
  } else if (cmd === 'password') {
    openPwdDialog()
  } else if (cmd === 'profile') {
    router.push('/profile').catch(() => {})
  }
}

onMounted(() => {
  loadNotices()
  noticeTimer = window.setInterval(loadNotices, 60 * 1000)
  // 兼容旧缓存：登录态存在但缺 roleKey 时刷新一次用户信息
  if (!userStore.userInfo?.roleKey) {
    userStore.fetchUserInfo()
  }
})
onBeforeUnmount(() => {
  if (noticeTimer) window.clearInterval(noticeTimer)
})
</script>

<style scoped>
.layout-container { height: 100vh; }

/* ---------- 侧边栏：深蓝灰 + 药丸选中 ---------- */
.layout-aside {
  background: var(--water-sidebar-bg);
  transition: width 0.25s;
  overflow-x: hidden;
  display: flex;
  flex-direction: column;
}
.brand-area {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  flex-shrink: 0;
}
.brand-logo {
  width: 30px;
  height: 30px;
  border-radius: 8px;
  background: linear-gradient(135deg, #1684fc, #0ea5e9);
  color: #fff;
  font-size: 15px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.brand-name {
  color: #fff;
  font-size: 15px;
  font-weight: 600;
  white-space: nowrap;
  letter-spacing: 0.5px;
}
.menu-scrollbar { flex: 1; }

.layout-aside :deep(.el-menu) {
  border-right: none;
  padding: 4px 0;
}
.layout-aside :deep(.el-menu-item-group__title) {
  color: #5c6f84;
  font-size: 12px;
  padding: 12px 20px 4px !important;
}
.layout-aside :deep(.el-menu--collapse .el-menu-item-group__title) { display: none; }
.layout-aside :deep(.el-menu-item) {
  height: 42px;
  line-height: 42px;
  margin: 3px 10px;
  border-radius: 6px;
  transition: all 0.2s;
}
.layout-aside :deep(.el-menu-item:hover) {
  background: rgba(255, 255, 255, 0.07);
  color: #fff;
}
.layout-aside :deep(.el-menu-item.is-active) {
  background: var(--el-color-primary);
  color: #fff;
}

/* ---------- 顶栏：白底 + 面包屑 ---------- */
.layout-header {
  background: #fff;
  border-bottom: 1px solid #e8ecf1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 16px;
  box-shadow: 0 1px 2px rgba(0, 21, 41, 0.04);
  z-index: 5;
}
.header-left { display: flex; align-items: center; gap: 14px; }
.collapse-btn { font-size: 18px; color: #606266; cursor: pointer; }
.collapse-btn:hover { color: var(--el-color-primary); }
.header-right { display: flex; align-items: center; gap: 18px; }
.header-icon { font-size: 17px; color: #606266; cursor: pointer; }
.header-icon:hover { color: var(--el-color-primary); }

/* ---------- 通知铃铛 ---------- */
.bell-wrap { position: relative; display: inline-flex; cursor: pointer; outline: none; }
.bell-badge {
  position: absolute;
  top: -6px;
  right: -8px;
  background: #f56c6c;
  color: #fff;
  font-size: 10px;
  line-height: 1;
  padding: 2px 5px;
  border-radius: 8px;
  border: 1px solid #fff;
}
.notice-panel { max-height: 420px; overflow-y: auto; }
.notice-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
  color: #303133;
  padding-bottom: 8px;
  border-bottom: 1px solid #f0f2f5;
}
.notice-section-title {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  color: #909399;
  margin: 10px 0 4px;
}
.notice-empty { text-align: center; color: #c0c4cc; font-size: 13px; padding: 12px 0; }
.notice-item {
  padding: 8px 0;
  border-bottom: 1px dashed #f0f2f5;
}
.notice-item:last-child { border-bottom: none; }
.notice-title { font-size: 13px; font-weight: 600; color: #303133; display: flex; align-items: center; gap: 6px; }
.notice-content {
  font-size: 12px;
  color: #909399;
  margin-top: 4px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.notice-meta { font-size: 11px; color: #c0c4cc; margin-top: 4px; }
.user-info {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  color: #303133;
  outline: none;
}
.user-name { font-size: 13px; }

/* ---------- 主内容区 ---------- */
.layout-body { height: 100vh; overflow: hidden; }
.layout-main {
  background: var(--water-page-bg);
  padding: 16px;
  overflow-y: auto;
}
.route-loading {
  min-height: 240px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #909399;
  font-size: 14px;
}
</style>
