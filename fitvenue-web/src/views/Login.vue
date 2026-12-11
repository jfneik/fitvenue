<script setup>
import { onBeforeUnmount, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { KeyRound, Lock, Smartphone, User, Zap } from 'lucide-vue-next'
import SportEmblem from '../components/SportEmblem.vue'
import { login, register, sendCode } from '../api/user'
import { useUserStore } from '../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const tab = ref('login')
const submitLoading = ref(false)

/* ---------- 登录 ---------- */
const loginForm = reactive({ username: '', password: '' })
const loginRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}
const loginRef = ref(null)

async function doLogin() {
  try {
    await loginRef.value.validate()
  } catch {
    return
  }
  submitLoading.value = true
  try {
    const data = await login({ username: loginForm.username, password: loginForm.password })
    userStore.setLogin(data)
    ElMessage.success('登录成功')
    router.push(route.query.redirect || '/')
  } catch {
    /* 错误提示已统一处理 */
  } finally {
    submitLoading.value = false
  }
}

/* ---------- 注册 ---------- */
const regForm = reactive({ username: '', nickname: '', password: '', phone: '', code: '' })
const regRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 32, message: '用户名 3-32 个字符', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码 6-32 位', trigger: 'blur' }
  ],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' }
  ],
  code: [{ required: true, message: '请输入验证码', trigger: 'blur' }]
}
const regRef = ref(null)

const countdown = ref(0)
const sending = ref(false)
let timer = null

function startCountdown() {
  countdown.value = 60
  timer = setInterval(() => {
    countdown.value--
    if (countdown.value <= 0) {
      clearInterval(timer)
      timer = null
    }
  }, 1000)
}

onBeforeUnmount(() => {
  if (timer) clearInterval(timer)
})

async function getCode() {
  try {
    await regRef.value.validateField('phone')
  } catch {
    return
  }
  if (countdown.value > 0 || sending.value) return
  sending.value = true
  try {
    const data = await sendCode(regForm.phone)
    startCountdown()
    if (data && typeof data === 'object' && 'code' in (data || {})) {
      ElMessageBox.alert(`本次模拟验证码：${data.code}`, '发送成功', { confirmButtonText: '知道了' })
    } else if (data && typeof data !== 'object') {
      ElMessageBox.alert(`本次模拟验证码：${data}`, '发送成功', { confirmButtonText: '知道了' })
    } else {
      ElMessage.success('验证码已发送（模拟），请查看提示')
    }
  } catch {
    /* 错误提示已统一处理 */
  } finally {
    sending.value = false
  }
}

async function doRegister() {
  try {
    await regRef.value.validate()
  } catch {
    return
  }
  submitLoading.value = true
  try {
    await register({ ...regForm })
    ElMessage.success('注册成功，请登录')
    loginForm.username = regForm.username
    loginForm.password = ''
    tab.value = 'login'
  } catch {
    /* 错误提示已统一处理 */
  } finally {
    submitLoading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <!-- 左：球场矢量品牌海报 -->
    <aside class="showcase court-lines fv-noise">
      <div class="glow" aria-hidden="true"></div>
      <SportEmblem sport="badminton" class="poster-emblem" />
      <div class="showcase-inner">
        <div class="logo-row">
          <span class="mini-mark" aria-hidden="true">
            <Zap :size="15" :stroke-width="2.2" />
          </span>
          <span class="mini-name fv-mono">FITVENUE ARENA</span>
        </div>
        <h1 class="slogan">
          把好场地<br />
          <span class="grad">抢在别人</span>前面
        </h1>
        <p class="sub">羽毛球 · 篮球 · 网球 — 在线抢场、拼场 AA、到场打卡</p>
        <ul class="feats">
          <li><b class="fv-mono">01</b>高峰期秒级锁场，Redis + Lua 原子扣减防超卖</li>
          <li><b class="fv-mono">02</b>发起拼场自动成团，截止未满自动全额退款</li>
          <li><b class="fv-mono">03</b>15 分钟未支付自动释放，把黄金时段留给球友</li>
        </ul>
        <div class="sport-chips">
          <span class="s-chip">羽毛球</span>
          <span class="s-chip">篮球</span>
          <span class="s-chip">网球</span>
          <span class="s-chip">智能核销</span>
        </div>
      </div>
    </aside>

    <!-- 右：表单区 -->
    <section class="form-side">
      <div class="form-card fv-card">
        <div class="form-brand">
          <div class="form-title">{{ tab === 'login' ? '欢迎回来' : '加入悦动场馆' }}</div>
          <div class="form-sub">{{ tab === 'login' ? '登录账号，继续你的场馆预约与拼场' : '创建账号，开启你的运动热力记录' }}</div>
        </div>

        <div class="seg" role="tablist">
          <button
            type="button"
            role="tab"
            :aria-selected="tab === 'login'"
            class="seg-btn"
            :class="{ on: tab === 'login' }"
            @click="tab = 'login'"
          >
            登录
          </button>
          <button
            type="button"
            role="tab"
            :aria-selected="tab === 'register'"
            class="seg-btn"
            :class="{ on: tab === 'register' }"
            @click="tab = 'register'"
          >
            注册
          </button>
          <span class="seg-thumb" :class="{ right: tab === 'register' }" aria-hidden="true"></span>
        </div>

        <el-form
          v-show="tab === 'login'"
          ref="loginRef"
          :model="loginForm"
          :rules="loginRules"
          size="large"
          @keyup.enter="doLogin"
        >
          <el-form-item prop="username">
            <el-input v-model="loginForm.username" placeholder="用户名" clearable>
              <template #prefix><User :size="15" :stroke-width="1.9" aria-hidden="true" /></template>
            </el-input>
          </el-form-item>
          <el-form-item prop="password">
            <el-input v-model="loginForm.password" type="password" show-password placeholder="密码">
              <template #prefix><Lock :size="15" :stroke-width="1.9" aria-hidden="true" /></template>
            </el-input>
          </el-form-item>
          <button type="button" class="submit-btn" :disabled="submitLoading" @click="doLogin">
            {{ submitLoading ? '登录中…' : '登 录' }}
          </button>
          <div class="demo-tip fv-mono">演示账号：admin / 123456 · demo / 123456</div>
        </el-form>

        <el-form
          v-show="tab === 'register'"
          ref="regRef"
          :model="regForm"
          :rules="regRules"
          size="large"
          @keyup.enter="doRegister"
        >
          <el-form-item prop="username">
            <el-input v-model="regForm.username" placeholder="用户名（3-32 字符）" clearable>
              <template #prefix><User :size="15" :stroke-width="1.9" aria-hidden="true" /></template>
            </el-input>
          </el-form-item>
          <el-form-item prop="nickname">
            <el-input v-model="regForm.nickname" placeholder="昵称" clearable>
              <template #prefix><User :size="15" :stroke-width="1.9" aria-hidden="true" /></template>
            </el-input>
          </el-form-item>
          <el-form-item prop="password">
            <el-input v-model="regForm.password" type="password" show-password placeholder="密码（至少 6 位）">
              <template #prefix><Lock :size="15" :stroke-width="1.9" aria-hidden="true" /></template>
            </el-input>
          </el-form-item>
          <el-form-item prop="phone">
            <el-input v-model="regForm.phone" placeholder="手机号" maxlength="11">
              <template #prefix><Smartphone :size="15" :stroke-width="1.9" aria-hidden="true" /></template>
            </el-input>
          </el-form-item>
          <el-form-item prop="code">
            <div class="code-row">
              <el-input v-model="regForm.code" placeholder="验证码" maxlength="6">
                <template #prefix><KeyRound :size="15" :stroke-width="1.9" aria-hidden="true" /></template>
              </el-input>
              <button type="button" class="code-btn fv-mono" :disabled="countdown > 0 || sending" @click="getCode">
                {{ sending ? '发送中…' : countdown > 0 ? `${countdown}s` : '获取验证码' }}
              </button>
            </div>
          </el-form-item>
          <button type="button" class="submit-btn" :disabled="submitLoading" @click="doRegister">
            {{ submitLoading ? '注册中…' : '注 册' }}
          </button>
        </el-form>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login-page {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 1fr);
  gap: 28px;
  align-items: stretch;
  min-height: calc(100vh - 200px);
}

@media (max-width: 900px) {
  .login-page {
    grid-template-columns: 1fr;
  }
  .showcase {
    min-height: 220px;
  }
}

.showcase {
  position: relative;
  border-radius: var(--fv-radius-xl);
  background: linear-gradient(150deg, var(--fv-ink-2) 0%, var(--fv-ink) 55%, var(--fv-ink-3) 100%);
  overflow: hidden;
  display: flex;
  align-items: center;
}

.showcase::after {
  content: '';
  position: absolute;
  inset: 0;
  border-radius: var(--fv-radius-xl);
  padding: 1px;
  background: linear-gradient(150deg, rgba(255, 255, 255, 0.28), rgba(255, 255, 255, 0.04) 45%, rgba(255, 138, 61, 0.34));
  -webkit-mask: linear-gradient(var(--fv-on-dark) 0 0) content-box, linear-gradient(var(--fv-on-dark) 0 0);
  -webkit-mask-composite: xor;
  mask: linear-gradient(var(--fv-on-dark) 0 0) content-box, linear-gradient(var(--fv-on-dark) 0 0);
  mask-composite: exclude;
  pointer-events: none;
}

.poster-emblem {
  position: absolute;
  right: -30px;
  bottom: -24px;
  width: 340px;
  height: 226px;
  opacity: 0.22;
}

.glow {
  position: absolute;
  width: 420px;
  height: 420px;
  border-radius: 50%;
  right: -120px;
  bottom: -160px;
  background: radial-gradient(circle, rgba(244, 88, 28, 0.42), transparent 65%);
  filter: blur(10px);
  animation: breathe 5.5s ease-in-out infinite;
}

@keyframes breathe {
  0%, 100% { transform: scale(1); opacity: 0.9; }
  50% { transform: scale(1.1); opacity: 1; }
}

.showcase-inner {
  position: relative;
  padding: 44px 44px;
  color: var(--fv-on-dark);
  z-index: 1;
}

.logo-row {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.mini-mark {
  width: 26px;
  height: 26px;
  border-radius: 8px;
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.mini-name {
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.14em;
  color: var(--fv-on-dark-muted);
}

.slogan {
  margin: 26px 0 10px;
  font-size: 40px;
  line-height: 1.2;
  font-weight: 850;
  letter-spacing: -0.02em;
}

.slogan .grad {
  background: var(--fv-primary-grad-light);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.sub {
  color: var(--fv-on-dark-soft);
  font-size: 13.5px;
  margin: 0 0 28px;
}

.feats {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 13px;
}

.feats li {
  display: flex;
  align-items: baseline;
  gap: 12px;
  color: var(--fv-on-dark-muted);
  font-size: 13.5px;
}

.feats b {
  font-size: 11px;
  color: var(--fv-primary-soft);
  border: 1px solid color-mix(in srgb, var(--fv-primary-soft) 40%, transparent);
  border-radius: 6px;
  padding: 1px 6px;
}

.sport-chips {
  margin-top: 30px;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.s-chip {
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  color: var(--fv-on-dark-muted);
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.14);
}

.form-side {
  display: flex;
  align-items: center;
  justify-content: center;
}

.form-card {
  width: 100%;
  max-width: 420px;
  padding: 34px 34px 28px;
  border-radius: var(--fv-radius-xl);
  box-shadow: var(--fv-shadow-md);
}

.form-title {
  font-size: 23px;
  font-weight: 850;
  color: var(--fv-text);
  letter-spacing: -0.02em;
}

.form-sub {
  margin: 4px 0 20px;
  font-size: 13px;
  color: var(--fv-text-3);
}

.seg {
  position: relative;
  display: grid;
  grid-template-columns: 1fr 1fr;
  background: var(--fv-bg-soft);
  border-radius: 999px;
  padding: 4px;
  margin-bottom: 20px;
}

.seg-btn {
  position: relative;
  z-index: 1;
  height: 36px;
  border: none;
  background: transparent;
  border-radius: 999px;
  font-family: inherit;
  font-size: 14px;
  font-weight: 650;
  color: var(--fv-text-2);
  cursor: pointer;
  transition: color var(--fv-trans-fast);
}

.seg-btn.on {
  color: var(--fv-on-brand);
}

.seg-thumb {
  position: absolute;
  top: 4px;
  left: 4px;
  width: calc(50% - 4px);
  height: calc(100% - 8px);
  border-radius: 999px;
  background: var(--fv-primary-grad);
  box-shadow: var(--fv-shadow-primary-sm);
  transition: transform 0.28s var(--fv-ease);
}

.seg-thumb.right {
  transform: translateX(100%);
}

.submit-btn {
  width: 100%;
  height: 44px;
  margin-top: 2px;
  border: none;
  border-radius: var(--fv-radius);
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  font-family: inherit;
  font-size: 15px;
  font-weight: 800;
  letter-spacing: 3px;
  cursor: pointer;
  box-shadow: var(--fv-glass-highlight), var(--fv-shadow-primary);
  transition: transform var(--fv-trans-fast), filter var(--fv-trans-fast);
}

.submit-btn:hover:not(:disabled) {
  transform: translateY(-1px);
  filter: brightness(1.06);
}

.submit-btn:disabled {
  opacity: 0.7;
  cursor: wait;
}

.demo-tip {
  margin-top: 14px;
  text-align: center;
  font-size: 12px;
  color: var(--fv-text-3);
}

.code-row {
  display: flex;
  gap: 10px;
  width: 100%;
}

.code-btn {
  flex-shrink: 0;
  min-width: 108px;
  border: 1px solid var(--fv-primary-tint-border);
  background: var(--fv-primary-tint);
  color: var(--fv-primary);
  border-radius: var(--fv-radius);
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  transition: opacity var(--fv-trans-fast);
}

.code-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

@media (max-width: 520px) {
  .showcase-inner {
    padding: 28px 22px;
  }
  .slogan {
    font-size: 30px;
  }
  .form-card {
    padding: 24px 20px;
  }
}
</style>
