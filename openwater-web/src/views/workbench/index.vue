<template>
  <div class="workbench-container">
    <!-- 问候语 -->
    <div class="greet-card">
      <div>
        <div class="greet-text">{{ greet }}，{{ userStore.userInfo?.nickname || userStore.userInfo?.username || '管理员' }}！</div>
        <div class="greet-sub">{{ todayStr }} · 水务数据资源整合平台工作台</div>
      </div>
      <el-icon class="greet-icon"><Operation /></el-icon>
    </div>

    <!-- 待办 -->
    <el-row :gutter="12" class="todo-row">
      <el-col :span="6" v-for="t in todos" :key="t.label">
        <div class="todo-card" :class="t.color" @click="t.to && router.push(t.to)">
          <el-icon :size="26" class="todo-icon"><component :is="t.icon" /></el-icon>
          <div class="todo-info">
            <div class="todo-value">{{ t.value }}</div>
            <div class="todo-label">{{ t.label }}</div>
          </div>
          <el-icon class="todo-arrow"><ArrowRight /></el-icon>
        </div>
      </el-col>
    </el-row>

    <el-row :gutter="12">
      <!-- 快捷入口 -->
      <el-col :span="14">
        <el-card style="margin-bottom: 12px">
          <template #header><span>快捷入口</span></template>
          <div class="shortcut-grid">
            <div class="shortcut" v-for="s in shortcuts" :key="s.label" @click="router.push(s.to)">
              <el-icon :size="22" :style="{ color: s.color }"><component :is="s.icon" /></el-icon>
              <span class="shortcut-label">{{ s.label }}</span>
            </div>
          </div>
        </el-card>

        <!-- 最近工单 -->
        <el-card>
          <template #header>
            <div class="card-header">
              <span>最近工单</span>
              <el-button link type="primary" @click="router.push('/ops/workorder')">全部 →</el-button> <!-- T1-R：quality 评审整改——/workorder 死链→/ops/workorder -->
            </div>
          </template>
          <div v-if="recentOrders.length === 0" class="empty-tip">暂无工单</div>
          <div v-for="o in recentOrders" :key="o.id" class="feed-item">
            <el-tag size="small" :type="o.status === 0 ? 'danger' : o.status === 1 ? 'warning' : 'success'">
              {{ o.status === 0 ? '待派单' : o.status === 1 ? '处理中' : '已完成' }}
            </el-tag>
            <span class="feed-title">{{ o.title }}</span>
            <span class="feed-time">{{ (o.createTime || '').replace('T', ' ').slice(0, 16) }}</span>
          </div>
        </el-card>
      </el-col>

      <el-col :span="10">
        <!-- 系统动态（公告） -->
        <el-card style="margin-bottom: 12px">
          <template #header><span>系统公告</span></template>
          <div v-if="notices.length === 0" class="empty-tip">暂无公告</div>
          <div v-for="n in notices" :key="n.id" class="feed-item">
            <el-tag size="small" :type="n.noticeType === 1 ? 'warning' : 'primary'" effect="plain">
              {{ n.noticeType === 1 ? '通知' : '公告' }}
            </el-tag>
            <span class="feed-title">{{ n.title }}</span>
            <span class="feed-time">{{ (n.createTime || '').slice(5, 16).replace('T', ' ') }}</span>
          </div>
        </el-card>

        <!-- 服务状态 -->
        <el-card>
          <template #header>
            <div class="card-header">
              <span>服务健康</span>
              <el-button link type="primary" @click="router.push('/system')">详情 →</el-button>
            </div>
          </template>
          <div v-if="healthLoading" class="empty-tip">检测中…</div>
          <template v-else>
            <div class="health-summary">
              <span class="status-dot" :class="healthAllUp ? 'ok' : 'bad'" />
              {{ healthAllUp ? '全部服务在线' : `${healthDown} 项离线` }}
              <span class="health-time">{{ healthCheckedAt }}</span>
            </div>
            <div class="health-tags">
              <el-tag v-for="s in healthServices" :key="s.address" size="small"
                :type="s.up ? 'success' : 'danger'" effect="plain" class="health-tag">
                {{ s.name.replace('服务', '') }}
              </el-tag>
            </div>
          </template>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import {
  Bell, Suitcase, DocumentChecked, Tickets, Plus, Edit, Money,
  Warning, Monitor, User, Odometer, Operation, ArrowRight
} from '@element-plus/icons-vue'
import { useUserStore } from '@/store/user'
import { alarmStats } from '@/api/alarm'
import { orderStats, pageOrders } from '@/api/workorder'
import { pageCustomerApplies } from '@/api/customer'
import { pageUrge } from '@/api/urge'
import { latestNotices } from '@/api/notice'
import { request } from '@/api/request'

const router = useRouter()
const userStore = useUserStore()

const hour = new Date().getHours()
const greet = hour < 6 ? '凌晨好' : hour < 12 ? '早上好' : hour < 14 ? '中午好' : hour < 18 ? '下午好' : '晚上好'
const todayStr = new Date().toLocaleDateString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'long' })

const alarmTotal = ref(0)
const pendingOrders = ref(0)
const pendingApplies = ref(0)
const overdueBills = ref(0)
const recentOrders = ref<any[]>([])
const notices = ref<any[]>([])
const healthServices = ref<any[]>([])
const healthAllUp = ref(true)
const healthDown = ref(0)
const healthCheckedAt = ref('')
const healthLoading = ref(true)

// T1-R：quality 评审整改——待办卡 4 处死链对齐 A6 全路径路由真值（/alarm→/ops/alarm、/workorder→/ops/workorder、/customer→/asset/customer、/urge→/billing/urge）
const todos = computed(() => [
  { label: '未处理报警', value: alarmTotal.value, icon: Bell, color: 'danger', to: '/ops/alarm' },
  { label: '待派单工单', value: pendingOrders.value, icon: Suitcase, color: 'warning', to: '/ops/workorder' },
  { label: '待审核变更', value: pendingApplies.value, icon: DocumentChecked, color: 'primary', to: '/asset/customer' },
  { label: '逾期催缴账单', value: overdueBills.value, icon: Tickets, color: 'danger', to: '/billing/urge' }
])

// T1-R：quality 评审整改——快捷入口 6 处死链对齐 A6 全路径真值（/customer→/asset/customer、/meterinfo→/asset/meter、
// /billing→/billing/bill、/payment→/payment/pay、/alarm→/ops/alarm、/workorder→/ops/workorder）；
// 数据大屏卡砍除（/bigscreen 路由未建，后端无对应页面）
const shortcuts = [
  { label: '客户档案', icon: User, color: '#1684fc', to: '/asset/customer' },
  { label: '表务管理', icon: Odometer, color: '#67c23a', to: '/asset/meter' },
  { label: '账单管理', icon: Edit, color: '#e6a23c', to: '/billing/bill' },
  { label: '支付管理', icon: Money, color: '#9a66e8', to: '/payment/pay' },
  { label: '系统监控', icon: Monitor, color: '#909399', to: '/system' },
  { label: '报警中心', icon: Warning, color: '#f56c6c', to: '/ops/alarm' },
  { label: '工单管理', icon: Operation, color: '#2ee6ca', to: '/ops/workorder' }
]

async function loadAll() {
  const results = await Promise.allSettled([
    alarmStats(),
    orderStats(),
    pageCustomerApplies({ status: 0, size: 1, current: 1 }),
    pageUrge({ current: 1, size: 1 }),
    pageOrders({ current: 1, size: 5 }),
    latestNotices(5),
    request<any>({ url: '/system/system/health', method: 'get' })
  ])
  const [alarm, wostats, applies, urge, orders, notice, health] = results.map(r =>
    r.status === 'fulfilled' ? r.value : null
  )
  if (alarm?.code === 200 && alarm.data) alarmTotal.value = Number(alarm.data.total || 0)
  if (wostats?.code === 200 && wostats.data) pendingOrders.value = Number(wostats.data.pending || 0)
  if (applies?.code === 200) pendingApplies.value = Number(applies.data?.total || 0)
  if (urge?.code === 200) overdueBills.value = Number(urge.data?.total || 0)
  if (orders?.code === 200 && orders.data) recentOrders.value = orders.data.records || []
  if (notice?.code === 200 && notice.data) notices.value = notice.data
  if (health?.code === 200 && health.data) {
    healthServices.value = (health.data.items || []).filter(
      (i: any) => /^127\.0\.0\.1:80\d{2}$/.test(i.address)
    )
    healthAllUp.value = !!health.data.allUp
    healthDown.value = Number(health.data.down || 0)
    healthCheckedAt.value = health.data.checkedAt || ''
  }
  healthLoading.value = false
}

onMounted(loadAll)
</script>

<style scoped>
.workbench-container { padding: 16px; }

.greet-card {
  background: linear-gradient(120deg, #1684fc 0%, #0ea5e9 70%);
  border-radius: 10px;
  padding: 20px 24px;
  color: #fff;
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
  box-shadow: 0 4px 16px rgba(22, 132, 252, 0.35);
}
.greet-text { font-size: 20px; font-weight: 700; }
.greet-sub { font-size: 13px; opacity: 0.85; margin-top: 6px; }
.greet-icon { font-size: 40px; opacity: 0.4; }

.todo-card {
  background: #fff;
  border-radius: 8px;
  padding: 16px;
  display: flex;
  align-items: center;
  gap: 14px;
  cursor: pointer;
  box-shadow: 0 1px 4px rgba(0, 21, 41, 0.08);
  transition: all 0.2s;
  margin-bottom: 12px;
}
.todo-card:hover { transform: translateY(-2px); box-shadow: 0 4px 12px rgba(0, 21, 41, 0.12); }
.todo-card .todo-icon { color: #909399; }
.todo-card.danger .todo-icon { color: #f56c6c; }
.todo-card.warning .todo-icon { color: #e6a23c; }
.todo-card.primary .todo-icon { color: #1684fc; }
.todo-value { font-size: 26px; font-weight: 700; color: #303133; line-height: 1.1; }
.todo-card.danger .todo-value { color: #f56c6c; }
.todo-label { font-size: 13px; color: #909399; margin-top: 2px; }
.todo-arrow { margin-left: auto; color: #c0c4cc; }

.shortcut-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; }
.shortcut {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 14px 0;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.2s;
}
.shortcut:hover { background: #ecf5ff; }
.shortcut-label { font-size: 13px; color: #606266; }

.feed-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 0;
  border-bottom: 1px dashed #f0f2f5;
  font-size: 13px;
}
.feed-item:last-child { border-bottom: none; }
.feed-title { flex: 1; color: #303133; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.feed-time { color: #c0c4cc; font-size: 12px; flex-shrink: 0; }
.empty-tip { text-align: center; color: #c0c4cc; font-size: 13px; padding: 16px 0; }

.card-header { display: flex; justify-content: space-between; align-items: center; }

.health-summary { display: flex; align-items: center; gap: 8px; font-size: 14px; font-weight: 600; color: #303133; }
.health-time { font-size: 12px; color: #c0c4cc; font-weight: 400; margin-left: auto; }
.health-tags { margin-top: 12px; display: flex; flex-wrap: wrap; gap: 6px; }
.health-tag { margin: 0; }
</style>
