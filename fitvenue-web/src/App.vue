<script setup>
import { ElMessage } from 'element-plus'
import { ChevronDown, Moon, Sun } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { useUserStore } from './stores/user'
import { useTheme } from './composables/useTheme'

const router = useRouter()
const user = useUserStore()
const { theme, toggle } = useTheme()

function onLogout() {
  user.logout()
  ElMessage.success('已退出登录')
  router.push('/')
}
</script>

<template>
  <div class="layout">
    <header class="header fv-glass">
      <div class="header-inner">
        <RouterLink to="/" class="brand">
          <svg class="brand-mark" viewBox="0 0 32 32" aria-hidden="true">
            <defs>
              <linearGradient id="fv-logo-g" x1="0" y1="0" x2="1" y2="1">
                <stop offset="0" stop-color="#ff8a3d" />
                <stop offset="1" stop-color="#e04a12" />
              </linearGradient>
            </defs>
            <circle cx="16" cy="16" r="14" fill="url(#fv-logo-g)" />
            <path
              d="M6.5 5.5c6.5 4.5 8.5 7 12 20.5"
              stroke="rgba(255,255,255,.92)"
              stroke-width="2"
              fill="none"
              stroke-linecap="round"
            />
            <path
              d="M25.5 5.5c-6.5 4.5-8.5 7-12 20.5"
              stroke="rgba(255,255,255,.55)"
              stroke-width="2"
              fill="none"
              stroke-linecap="round"
            />
          </svg>
          <span class="brand-name">悦动<em>场馆</em></span>
        </RouterLink>

        <nav class="nav" aria-label="主导航">
          <RouterLink to="/" class="nav-link" exact-active-class="active">首页</RouterLink>
          <RouterLink to="/groups" class="nav-link" active-class="active">拼场大厅</RouterLink>
          <template v-if="user.isLogin">
            <RouterLink to="/my-orders" class="nav-link" active-class="active">我的订单</RouterLink>
            <RouterLink to="/profile" class="nav-link" active-class="active">个人中心</RouterLink>
            <RouterLink v-if="user.isAdmin" to="/admin" class="nav-link admin-link" active-class="active">
              管理后台
            </RouterLink>
          </template>
        </nav>

        <div class="right">
          <button
            type="button"
            class="theme-btn"
            :title="theme === 'dark' ? '切换到亮色模式' : '切换到暗色模式'"
            :aria-label="theme === 'dark' ? '切换到亮色模式' : '切换到暗色模式'"
            @click="toggle"
          >
            <Sun v-if="theme === 'dark'" :size="17" :stroke-width="1.8" aria-hidden="true" />
            <Moon v-else :size="17" :stroke-width="1.8" aria-hidden="true" />
          </button>

          <template v-if="user.isLogin">
            <el-dropdown trigger="click" @command="(cmd) => (cmd === 'logout' ? onLogout() : router.push(cmd))">
              <div class="user-chip" role="button" tabindex="0">
                <span class="avatar">{{ (user.displayName || '用')[0] }}</span>
                <span class="uname">{{ user.displayName }}</span>
                <ChevronDown :size="14" :stroke-width="1.8" class="caret" aria-hidden="true" />
              </div>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="/profile">个人中心</el-dropdown-item>
                  <el-dropdown-item command="/my-orders">我的订单</el-dropdown-item>
                  <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <button v-else type="button" class="login-btn" @click="router.push('/login')">登录 / 注册</button>
        </div>
      </div>
    </header>

    <main class="main">
      <RouterView v-slot="{ Component }">
        <Transition name="page" mode="out-in">
          <component :is="Component" />
        </Transition>
      </RouterView>
    </main>

    <footer class="footer">
      <div class="footer-inner">
        <div class="footer-brand">
          <strong>FitVenue</strong> · 校园 / 城市体育场馆在线预约与拼场平台
        </div>
        <div class="stack-chips">
          <span
            v-for="t in ['Spring Cloud Alibaba', 'Redis', 'RocketMQ', 'Seata', 'Elasticsearch', 'XXL-Job', 'Vue 3']"
            :key="t"
            class="chip fv-mono"
          >
            {{ t }}
          </span>
        </div>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.layout {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.header {
  position: sticky;
  top: 0;
  z-index: 100;
  border-bottom: 1px solid var(--fv-border);
  box-shadow: 0 1px 0 color-mix(in srgb, var(--fv-surface) 60%, transparent);
  transition: background var(--fv-trans), border-color var(--fv-trans);
}
.header-inner {
  max-width: 1200px;
  margin: 0 auto;
  height: 64px;
  display: flex;
  align-items: center;
  gap: 24px;
  padding: 0 16px;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  text-decoration: none;
  flex-shrink: 0;
}
.brand-mark {
  width: 30px;
  height: 30px;
  filter: drop-shadow(0 3px 8px color-mix(in srgb, var(--fv-primary) 42%, transparent));
}
.brand-name {
  font-size: 18.5px;
  font-weight: 800;
  color: var(--fv-text);
  letter-spacing: -0.01em;
}
.brand-name em {
  font-style: normal;
  background: var(--fv-primary-grad);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.nav {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 4px;
  min-width: 0;
  overflow-x: auto;
  scrollbar-width: none;
}
.nav::-webkit-scrollbar { display: none; }
.nav-link {
  position: relative;
  padding: 7px 14px;
  border-radius: 999px;
  color: var(--fv-text-2);
  text-decoration: none;
  font-size: 14px;
  font-weight: 550;
  white-space: nowrap;
  transition: color var(--fv-trans-fast), background var(--fv-trans-fast);
}
.nav-link:hover {
  color: var(--fv-text);
  background: var(--fv-bg-soft);
}
.nav-link.active {
  color: var(--fv-primary);
  background: var(--fv-primary-tint);
  font-weight: 700;
}
.admin-link {
  border: 1px dashed var(--fv-primary-tint-border);
}

.right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}
.theme-btn {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  border: 1px solid var(--fv-border);
  background: var(--fv-surface);
  color: var(--fv-text-2);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: transform var(--fv-trans-fast), color var(--fv-trans-fast), border-color var(--fv-trans-fast);
}
.theme-btn:hover {
  color: var(--fv-primary);
  border-color: var(--fv-primary-tint-border);
  transform: rotate(15deg);
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 12px 4px 4px;
  border-radius: 999px;
  border: 1px solid var(--fv-border);
  background: var(--fv-surface);
  cursor: pointer;
  transition: border-color var(--fv-trans-fast), box-shadow var(--fv-trans-fast);
}
.user-chip:hover {
  border-color: var(--fv-primary-tint-border);
  box-shadow: var(--fv-shadow-sm);
}
.avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  font-size: 13px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}
.uname {
  font-size: 13px;
  color: var(--fv-text);
  max-width: 90px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.caret {
  color: var(--fv-text-3);
}

.login-btn {
  height: 36px;
  padding: 0 18px;
  border: none;
  border-radius: 999px;
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  font-family: inherit;
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: var(--fv-shadow-primary-sm);
  transition: transform var(--fv-trans-fast), box-shadow var(--fv-trans-fast);
}
.login-btn:hover {
  transform: translateY(-1px);
  box-shadow: var(--fv-shadow-primary);
}

.main {
  flex: 1;
  width: 100%;
  max-width: 1200px;
  margin: 0 auto;
  padding: 22px 16px 44px;
}

.footer {
  border-top: 1px solid var(--fv-border);
  background: var(--fv-surface);
  transition: background var(--fv-trans), border-color var(--fv-trans);
}
.footer-inner {
  max-width: 1200px;
  margin: 0 auto;
  padding: 16px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.footer-brand {
  color: var(--fv-text-3);
  font-size: 12.5px;
}
.footer-brand strong {
  color: var(--fv-text-2);
  font-weight: 700;
}
.stack-chips {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.chip {
  padding: 2px 9px;
  border-radius: 999px;
  border: 1px solid var(--fv-border);
  color: var(--fv-text-3);
  font-size: 11px;
  background: var(--fv-surface-2);
}

@media (max-width: 720px) {
  .header-inner {
    height: auto;
    flex-wrap: wrap;
    row-gap: 8px;
    column-gap: 12px;
    padding: 10px 14px 8px;
  }
  .brand-name {
    font-size: 17px;
  }
  .right {
    margin-left: auto;
  }
  .nav {
    order: 3;
    flex: 1 0 100%;
    padding-top: 6px;
    border-top: 1px solid var(--fv-border);
  }
  .nav-link {
    padding: 6px 12px;
    font-size: 13px;
  }
  .login-btn {
    padding: 0 14px;
    font-size: 12.5px;
  }
}
</style>
