<template>
  <div class="login-container">
    <!-- 背景装饰圆 -->
    <div class="deco-circle deco-1" />
    <div class="deco-circle deco-2" />

    <!-- 上升气泡 -->
    <div class="bubbles">
      <span v-for="n in 12" :key="n" class="bubble" :class="`bubble-${n}`" />
    </div>

    <!-- 底部多层波浪 -->
    <div class="waves">
      <svg class="wave wave-3" viewBox="0 0 2400 120" preserveAspectRatio="none">
        <path d="M0,70 C150,120 350,20 600,70 C850,120 1050,20 1200,70 C1350,120 1550,20 1800,70 C1950,120 2150,20 2400,70 V120 H0 Z" />
      </svg>
      <svg class="wave wave-2" viewBox="0 0 2400 120" preserveAspectRatio="none">
        <path d="M0,60 C150,110 350,10 600,60 C850,110 1050,10 1200,60 C1350,110 1550,10 1800,60 C1950,110 2150,10 2400,60 V120 H0 Z" />
      </svg>
      <svg class="wave wave-1" viewBox="0 0 2400 120" preserveAspectRatio="none">
        <path d="M0,55 C150,100 350,15 600,55 C850,100 1050,15 1200,55 C1350,100 1550,15 1800,55 C1950,100 2150,15 2400,55 V120 H0 Z" />
      </svg>
    </div>

    <!-- 玻璃拟态登录卡 -->
    <div class="login-card">
      <div class="login-brand">
        <div class="brand-logo">
          水
          <span class="ripple ripple-1" />
          <span class="ripple ripple-2" />
        </div>
        <h2 class="login-title">OpenWater</h2>
        <!-- B2-6（T6）：R-W7 品牌行授权——旧平台名「水务数据资源整合平台」及其英译残留改 OpenWater 品牌口径 -->
        <p class="login-sub">智慧水务开源平台</p>
      </div>
      <el-form :model="form" :rules="rules" ref="formRef" label-position="top" size="large" @keyup.enter="onLogin">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="请输入用户名" clearable :prefix-icon="User" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password clearable :prefix-icon="Lock" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="onLogin" class="login-btn">登 录</el-button>
        </el-form-item>
      </el-form>
      <div class="login-tip">默认账号：admin / admin123</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import { useUserStore } from '@/store/user'

const router = useRouter()
const userStore = useUserStore()
const formRef = ref<FormInstance>()
const loading = ref(false)

const form = reactive({
  username: '',
  password: ''
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function onLogin() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    loading.value = true
    try {
      await userStore.login({ username: form.username, password: form.password })
      ElMessage.success('登录成功')
      router.push('/report/dashboard') // T1-R：quality 评审整改——/dashboard 死链，登录后落驾驶舱（A6 全路径路由真值）
    } catch (e: any) {
      ElMessage.error(e?.message || '登录失败')
    } finally {
      loading.value = false
    }
  })
}
</script>

<style scoped>
.login-container {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #0ea5e9 0%, #1684fc 45%, #1d2b3a 100%);
  background-size: 200% 200%;
  animation: gradientFlow 14s ease-in-out infinite;
  position: relative;
  overflow: hidden;
}

/* 背景渐变缓慢流动 */
@keyframes gradientFlow {
  0%, 100% { background-position: 0% 50%; }
  50% { background-position: 100% 50%; }
}

/* 背景装饰圆 */
.deco-circle {
  position: absolute;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.08);
}
.deco-1 { width: 420px; height: 420px; top: -140px; right: -100px; }
.deco-2 { width: 300px; height: 300px; bottom: -100px; left: -80px; background: rgba(0, 212, 255, 0.10); }

/* ---------- 上升气泡 ---------- */
.bubbles { position: absolute; inset: 0; pointer-events: none; }
.bubble {
  position: absolute;
  bottom: -40px;
  border-radius: 50%;
  background: radial-gradient(circle at 30% 30%, rgba(255, 255, 255, 0.55), rgba(255, 255, 255, 0.08));
  box-shadow: inset 0 0 6px rgba(255, 255, 255, 0.35);
  opacity: 0;
  animation-name: bubbleRise, bubbleSway;
  animation-iteration-count: infinite;
  animation-timing-function: linear, ease-in-out;
}
@keyframes bubbleRise {
  0%   { transform: translateY(0) scale(0.6); opacity: 0; }
  8%   { opacity: 0.85; }
  90%  { opacity: 0.5; }
  100% { transform: translateY(-105vh) scale(1.15); opacity: 0; }
}
@keyframes bubbleSway {
  0%, 100% { margin-left: 0; }
  50% { margin-left: 18px; }
}
.bubble-1  { left: 6%;  width: 14px; height: 14px; animation-duration: 11s, 3.2s; animation-delay: 0s, 0s; }
.bubble-2  { left: 14%; width: 8px;  height: 8px;  animation-duration: 14s, 2.6s; animation-delay: -4s, 0s; }
.bubble-3  { left: 22%; width: 20px; height: 20px; animation-duration: 16s, 3.8s; animation-delay: -9s, 0s; }
.bubble-4  { left: 31%; width: 10px; height: 10px; animation-duration: 12s, 2.9s; animation-delay: -2s, 0s; }
.bubble-5  { left: 40%; width: 16px; height: 16px; animation-duration: 15s, 3.4s; animation-delay: -7s, 0s; }
.bubble-6  { left: 52%; width: 9px;  height: 9px;  animation-duration: 13s, 2.4s; animation-delay: -5s, 0s; }
.bubble-7  { left: 61%; width: 22px; height: 22px; animation-duration: 18s, 4s;   animation-delay: -11s, 0s; }
.bubble-8  { left: 70%; width: 12px; height: 12px; animation-duration: 12.5s, 3s; animation-delay: -3s, 0s; }
.bubble-9  { left: 79%; width: 17px; height: 17px; animation-duration: 14.5s, 3.5s; animation-delay: -8s, 0s; }
.bubble-10 { left: 88%; width: 9px;  height: 9px;  animation-duration: 11.5s, 2.7s; animation-delay: -6s, 0s; }
.bubble-11 { left: 94%; width: 13px; height: 13px; animation-duration: 15.5s, 3.1s; animation-delay: -1s, 0s; }
.bubble-12 { left: 47%; width: 7px;  height: 7px;  animation-duration: 10s, 2.2s; animation-delay: -10s, 0s; }

/* ---------- 底部多层波浪 ---------- */
.waves {
  position: absolute;
  bottom: 0;
  left: 0;
  width: 100%;
  height: 130px;
  pointer-events: none;
}
.wave {
  position: absolute;
  bottom: 0;
  left: 0;
  width: 200%;
  height: 100%;
  fill: rgba(255, 255, 255, 0.12);
}
.wave-1 { animation: waveDrift 9s linear infinite; fill: rgba(255, 255, 255, 0.16); }
.wave-2 { animation: waveDrift 14s linear infinite reverse; fill: rgba(255, 255, 255, 0.10); height: 86%; }
.wave-3 { animation: waveDrift 20s linear infinite; fill: rgba(13, 43, 58, 0.45); height: 70%; }
@keyframes waveDrift {
  from { transform: translateX(0); }
  to   { transform: translateX(-50%); }
}

/* ---------- 玻璃拟态卡片 ---------- */
.login-card {
  width: 400px;
  padding: 36px 36px 24px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(10px);
  box-shadow: 0 12px 40px rgba(0, 21, 41, 0.25);
  position: relative;
  z-index: 1;
}
@keyframes cardFloat {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-7px); }
}

.login-brand { text-align: center; margin-bottom: 22px; }
.brand-logo {
  width: 48px;
  height: 48px;
  margin: 0 auto 12px;
  border-radius: 12px;
  background: linear-gradient(135deg, #1684fc, #0ea5e9);
  color: #fff;
  font-size: 22px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 4px 12px rgba(22, 132, 252, 0.4);
  position: relative;
  animation: logoBob 3.2s ease-in-out infinite;
}
@keyframes logoBob {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-4px); }
}
/* Logo 水波涟漪 */
.ripple {
  position: absolute;
  inset: 0;
  border-radius: 12px;
  border: 2px solid rgba(22, 132, 252, 0.55);
  animation: rippleOut 2.4s ease-out infinite;
  pointer-events: none;
}
.ripple-2 { animation-delay: 1.2s; }
@keyframes rippleOut {
  0%   { transform: scale(1); opacity: 0.7; }
  100% { transform: scale(1.65) translateY(-6px); opacity: 0; }
}

.login-title {
  margin: 0;
  font-size: 19px;
  color: #1d2b3a;
  font-weight: 600;
}
.login-sub {
  margin: 4px 0 0;
  font-size: 12px;
  color: #94a3b8;
  letter-spacing: 1px;
}

.login-btn {
  width: 100%;
  letter-spacing: 6px;
  font-weight: 600;
}

.login-tip {
  margin-top: 8px;
  text-align: center;
  font-size: 12px;
  color: #94a3b8;
}

/* 无障碍：偏好减少动效时停用所有动画 */
@media (prefers-reduced-motion: reduce) {
  .login-container, .bubble, .wave, .login-card, .brand-logo, .ripple {
    animation: none !important;
  }
}
</style>
