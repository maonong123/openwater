<template>
  <div class="sysmon-container">
    <!-- 总体状态横幅 -->
    <el-card class="banner-card" :class="allUp ? 'banner-ok' : 'banner-bad'">
      <div class="banner">
        <div class="banner-left">
          <span class="status-dot" :class="allUp ? 'ok' : 'bad'" />
          <span class="banner-text">{{ allUp ? '全部服务运行正常' : `${downCount} 个服务异常，请尽快处理` }}</span>
        </div>
        <div class="banner-right">
          <span class="check-time">检测于 {{ checkedAt }}</span>
          <el-button type="primary" :icon="Refresh" :loading="loading" @click="loadHealth">立即刷新</el-button>
        </div>
      </div>
      <div class="banner-stats">
        <span>共 {{ items.length }} 项</span>
        <span class="ok-text">在线 {{ upCount }}</span>
        <span class="bad-text">离线 {{ downCount }}</span>
        <span class="auto-tip">{{ nextIn }}s 后自动刷新</span>
      </div>
    </el-card>

    <!-- 微服务 -->
    <el-card style="margin-bottom: 16px">
      <template #header><span>微服务（8）</span></template>
      <el-row :gutter="12">
        <el-col :span="6" v-for="s in services" :key="s.address">
          <div class="svc-card" :class="s.up ? 'up' : 'down'">
            <div class="svc-head">
              <span class="status-dot" :class="s.up ? 'ok' : 'bad'" />
              <span class="svc-name">{{ s.name }}</span>
            </div>
            <div class="svc-addr">{{ s.address }}</div>
            <div class="svc-latency">
              {{ s.up ? `延迟 ${s.latency} ms` : '离线' }}
            </div>
          </div>
        </el-col>
      </el-row>
    </el-card>

    <!-- 基础设施 -->
    <el-card>
      <template #header><span>基础设施</span></template>
      <el-row :gutter="12">
        <el-col :span="8" v-for="s in infra" :key="s.address">
          <div class="svc-card infra" :class="s.up ? 'up' : 'down'">
            <div class="svc-head">
              <span class="status-dot" :class="s.up ? 'ok' : 'bad'" />
              <span class="svc-name">{{ s.name }}</span>
            </div>
            <div class="svc-addr">{{ s.address }}</div>
            <div class="svc-latency">{{ s.up ? `延迟 ${s.latency} ms` : '离线' }}</div>
          </div>
        </el-col>
      </el-row>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { request } from '@/api/request'

interface HealthItem {
  name: string
  address: string
  up: boolean
  latency?: number | null
}

const items = ref<HealthItem[]>([])
const checkedAt = ref('-')
const loading = ref(false)
const REFRESH_SECONDS = 15
const nextIn = ref(REFRESH_SECONDS)
let refreshTimer: number | undefined
let countdownTimer: number | undefined

const services = computed(() => items.value.filter(i => /^127\.0\.0\.1:80\d{2}$/.test(i.address)))
const infra = computed(() => items.value.filter(i => !/^127\.0\.0\.1:80\d{2}$/.test(i.address)))
const allUp = computed(() => items.value.length > 0 && items.value.every(i => i.up))
const upCount = computed(() => items.value.filter(i => i.up).length)
const downCount = computed(() => items.value.filter(i => !i.up).length)

async function loadHealth() {
  loading.value = true
  nextIn.value = REFRESH_SECONDS
  try {
    const res = await request<any>({ url: '/system/system/health', method: 'get' })
    if (res.code === 200 && res.data) {
      items.value = res.data.items || []
      checkedAt.value = res.data.checkedAt || '-'
    }
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  loadHealth()
  refreshTimer = window.setInterval(loadHealth, REFRESH_SECONDS * 1000)
  countdownTimer = window.setInterval(() => {
    nextIn.value = nextIn.value > 0 ? nextIn.value - 1 : REFRESH_SECONDS
  }, 1000)
})
onBeforeUnmount(() => {
  if (refreshTimer) window.clearInterval(refreshTimer)
  if (countdownTimer) window.clearInterval(countdownTimer)
})
</script>

<style scoped>
.sysmon-container { padding: 16px; }

.banner-card { border-left: 4px solid var(--el-color-primary); margin-bottom: 16px; }
.banner-card.banner-ok { border-left-color: #67c23a; }
.banner-card.banner-bad { border-left-color: #f56c6c; }
.banner { display: flex; justify-content: space-between; align-items: center; }
.banner-left { display: flex; align-items: center; gap: 10px; }
.banner-text { font-size: 17px; font-weight: 700; color: #303133; }
.banner-right { display: flex; align-items: center; gap: 14px; }
.check-time { font-size: 12px; color: #909399; }
.banner-stats { display: flex; gap: 18px; font-size: 13px; color: #606266; margin-top: 10px; }
.ok-text { color: #67c23a; }
.bad-text { color: #f56c6c; }
.auto-tip { color: #c0c4cc; }

.status-dot { width: 10px; height: 10px; border-radius: 50%; display: inline-block; }
.status-dot.ok { background: #67c23a; box-shadow: 0 0 6px rgba(103, 194, 58, 0.6); }
.status-dot.bad { background: #f56c6c; box-shadow: 0 0 6px rgba(245, 108, 108, 0.6); }

.svc-card {
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  padding: 14px 16px;
  margin-bottom: 12px;
  background: #fff;
}
.svc-card.up { border-left: 3px solid #67c23a; }
.svc-card.down { border-left: 3px solid #f56c6c; background: #fef5f5; }
.svc-head { display: flex; align-items: center; gap: 8px; }
.svc-name { font-weight: 600; color: #303133; }
.svc-addr { font-size: 12px; color: #909399; margin-top: 6px; font-family: Consolas, monospace; }
.svc-latency { font-size: 12px; color: #67c23a; margin-top: 4px; }
.svc-card.down .svc-latency { color: #f56c6c; font-weight: 600; }
</style>
