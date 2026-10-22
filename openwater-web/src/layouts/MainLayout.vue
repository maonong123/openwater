<template>
  <el-container class="layout-container">
    <el-aside :width="isCollapse ? '64px' : '210px'" class="layout-aside">
      <!-- 品牌区 -->
      <div class="brand-area">
        <div class="brand-logo">水</div>
        <span v-show="!isCollapse" class="brand-name">OpenWater 智慧水务</span>
      </div>

      <el-scrollbar class="menu-scrollbar">
        <!-- A5 动态菜单：V2~V13 DIR/MENU 节点全量渲染，path=路由 full path（与 A6 静态路由一致）。
             备案：在 plan 块基础上保留 :collapse/:collapse-transition 绑定（顶栏折叠按钮联动，plan 块未含）；
             icon 空值守卫移至 <component> 本身（plan 块置于 el-icon 上，闭包内 v-if 窄化在 vue-tsc 下不稳）。 -->
        <!-- T1-R：quality 评审整改——routes 拉取失败时侧栏空态备案（菜单加载失败文案） -->
        <div v-if="menuError && menus.length === 0" class="menu-error">
          <el-empty :image-size="60" description="菜单加载失败，请刷新重试" />
        </div>
        <el-menu
          :default-active="$route.path"
          :collapse="isCollapse"
          :collapse-transition="false"
          router
          background-color="#001529"
          text-color="#cfd8e3"
          active-text-color="#fff"
        >
          <template v-for="m in menus" :key="m.id">
            <el-sub-menu v-if="m.children && m.children.length" :index="m.path">
              <template #title><el-icon><component v-if="m.icon" :is="m.icon" /></el-icon><span>{{ m.name }}</span></template>
              <el-menu-item v-for="c in m.children" :key="c.id" :index="c.path">{{ c.name }}</el-menu-item>
            </el-sub-menu>
            <el-menu-item v-else :index="m.path">
              <el-icon><component v-if="m.icon" :is="m.icon" /></el-icon><span>{{ m.name }}</span>
            </el-menu-item>
          </template>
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
          <!-- T1-R：quality 评审整改——数据大屏 icon push('/bigscreen') 砍除（路由未建，后端无对应页面） -->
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
                <!-- T1-R：quality 评审整改——/alarm 死链→/ops/alarm（A6 全路径路由真值） -->
                <el-tag :type="alarmTotal > 0 ? 'danger' : 'success'" size="small" @click="router.push('/ops/alarm')" style="cursor: pointer">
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
                <!-- P4-A1 恢复（Phase ④ Task 1）：修改密码入口恢复——后端 PUT /api/system/auth/password
                     已落地（T5 决议 B-c 砍除时备案的「后端补自助改密端点再恢复」条件达成），
                     弹窗改调新端点（api/login.ts changePassword） -->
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

    <!-- 修改密码弹窗（P4-A1 恢复：原款回置，提交走 api/login.ts changePassword → PUT /system/auth/password） -->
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
// P4-A1 恢复：改密函数改从 auth 域 api/login.ts 取用（指向新端点 /system/auth/password；
// 原款 import 自 @/api/user 的占位函数已于 T5 砍除）
import { changePassword } from '@/api/login'
import { alarmStats } from '@/api/alarm'
import { latestNotices, saveNotice, deleteNotice, type Notice } from '@/api/notice'
// A5 动态菜单数据源。备案：plan 块写默认导入 `import request from '@/api/request'`，
// 但业务调用须用具名 request（默认导出已 T1-R 砍除，见 api/request.ts 备案）；
// 同时 plan 块的 `import router from '@/router'` 与本文件既有 const router = useRouter() 冲突，复用既有实例。
import { request } from '@/api/request'

/* ---------- A5 动态菜单 ---------- */
// 备案：plan 块 MenuNode 含 parentId/menuType，后端 MenuTreeVO 实发 {id,name,path,component,icon,children}
//（grep MenuTreeVO 取证）——按盘面真值最小修正接口；模板仅消费 id/name/path/icon/children。
interface MenuNode { id: number; name: string; path: string; component: string | null; icon: string | null; children?: MenuNode[] }
const menus = ref<MenuNode[]>([])
const menuError = ref(false) // T1-R：quality 评审整改——菜单拉取失败空态标记

onMounted(async () => {
  // A5：动态菜单=GET /api/system/auth/routes（permsLoader.routeTreeOf），BUTTON(menuType=3) 已在后端过滤
  // T1-R：quality 评审整改——routes 拉取包 try/catch（原先失败未捕获，异常静默吞且无空态），失败置 menuError 侧栏显「菜单加载失败」
  try {
    const res = await request<MenuNode[]>({ url: '/system/auth/routes', method: 'get' })
    if (res.code === 200 && res.data) menus.value = res.data
  } catch {
    menuError.value = true
  }
})

const route = useRoute()
const router = useRouter()
// T1-R：quality 评审整改——死码砍除：go()/activeMenu 无模板与脚本引用（grep 实证），砍除
const userStore = useUserStore()
const isCollapse = ref(false)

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
// A3 适配备案：OpenWater profile 返回 roles[]（无旧 roleKey 字段），语义=是否管理员
const isAdmin = computed(() => (userStore.userInfo?.roles || []).includes('admin'))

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

// P4-A1 恢复（Phase ④ Task 1）：修改密码弹窗态/校验/openPwdDialog/handleChangePassword 随弹窗回置
// （原款自 1b0c7c2^ 取证；changePassword 改调 PUT /system/auth/password 新端点）。
// 成功路径沿原款：提示后清登录态跳 /login（改密后建议重登，与原版行为一致）。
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
  // 兼容旧缓存：登录态存在但缺 roles 时刷新一次用户信息（A3：profile 形状 roleKey→roles[]）
  // （T3：perms 重拉改由路由守卫承担——见 router/index.ts 备案，此处不再无条件重拉）
  if (!userStore.userInfo?.roles) {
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
/* T1-R：quality 评审整改——菜单拉取失败空态样式 */
.menu-error { padding: 24px 8px; }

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
