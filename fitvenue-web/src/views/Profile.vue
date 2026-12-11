<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  Award,
  Calendar,
  Check,
  CheckCircle2,
  Flame,
  Gift,
  PencilLine,
  ShieldCheck,
  Wallet,
  Zap
} from 'lucide-vue-next'
import { checkin, checkinCalendar, getMe, updateMe } from '../api/user'
import { claimCoupon, couponTemplates, myCoupons } from '../api/coupon'
import { useUserStore } from '../stores/user'
import EmptyState from '../components/EmptyState.vue'
import {
  COUPON_STATUS_MAP,
  couponFace,
  dateTimeShort,
  fmtDate,
  fmtMonth,
  GENDER_OPTIONS
} from '../utils/format'

const userStore = useUserStore()
const activeTab = ref('checkin')

/* ================= 我的资料与黑金通行证 ================= */
const profileLoading = ref(false)
const saving = ref(false)
const profileForm = reactive({ nickname: '', avatar: '', gender: 0 })

const creditNum = computed(() => {
  const n = Number(userStore.userInfo?.creditScore)
  return Number.isFinite(n) ? Math.max(0, Math.min(100, n)) : null
})

const creditTier = computed(() => {
  if (creditNum.value == null) return { label: '信用待同步', cls: 'mid' }
  if (creditNum.value >= 90) return { label: '卓越球友', cls: 'gold' }
  if (creditNum.value >= 60) return { label: '信用良好', cls: 'good' }
  return { label: '拼场受限', cls: 'warn' }
})

const RING_R = 24
const RING_C = 2 * Math.PI * RING_R
const creditOffset = computed(() => {
  const pct = creditNum.value == null ? 0 : creditNum.value / 100
  return RING_C * (1 - pct)
})

async function loadProfile() {
  profileLoading.value = true
  try {
    const me = await getMe()
    profileForm.nickname = me?.nickname || ''
    profileForm.avatar = me?.avatar || ''
    profileForm.gender = Number(me?.gender ?? 0)
  } catch {
    /* 错误已统一提示 */
  } finally {
    profileLoading.value = false
  }
}

async function saveProfile() {
  if (!profileForm.nickname.trim()) {
    ElMessage.warning('昵称不能为空')
    return
  }
  saving.value = true
  try {
    await updateMe({
      nickname: profileForm.nickname.trim(),
      avatar: profileForm.avatar.trim(),
      gender: profileForm.gender
    })
    userStore.setUserInfo({
      nickname: profileForm.nickname.trim(),
      avatar: profileForm.avatar.trim(),
      gender: profileForm.gender
    })
    ElMessage.success('资料已更新')
  } catch {
    /* 错误已统一提示 */
  } finally {
    saving.value = false
  }
}

/* ================= BitMap 运动打卡 ================= */
const month = ref(fmtMonth())
const calData = reactive({ daySet: new Set(), total: 0, streak: 0 })
const calLoading = ref(false)
const checking = ref(false)
const WEEK_HEADERS = ['一', '二', '三', '四', '五', '六', '日']

async function loadCalendar() {
  calLoading.value = true
  try {
    const data = await checkinCalendar(month.value)
    const rawDays = Array.isArray(data) ? data : data?.days || data?.checkinDays || []
    const daySet = new Set(
      rawDays.map((x) => {
        const s = String(x)
        return s.includes('-') ? Number(s.split('-')[2]) : Number(x)
      })
    )
    calData.daySet = daySet
    calData.total = Number(data?.total ?? data?.totalDays ?? rawDays.length) || 0
    calData.streak = Number(data?.streak ?? data?.streakDays ?? data?.continuousDays ?? 0) || 0
    calLoaded.value = true
  } catch {
    calData.daySet = new Set()
    calData.total = 0
    calData.streak = 0
  } finally {
    calLoading.value = false
  }
}

const calCells = computed(() => {
  const [y, m] = month.value.split('-').map(Number)
  if (!y || !m) return []
  const lead = (new Date(y, m - 1, 1).getDay() + 6) % 7
  const daysInMonth = new Date(y, m, 0).getDate()
  const today = fmtDate()
  const cells = []
  for (let i = 0; i < lead; i++) cells.push({ blank: true, key: `b${i}` })
  for (let d = 1; d <= daysInMonth; d++) {
    const dateStr = `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`
    cells.push({ day: d, key: d, checked: calData.daySet.has(d), today: dateStr === today })
  }
  return cells
})

const checkedToday = computed(() => calData.daySet.has(new Date().getDate()) && month.value === fmtMonth())

async function doCheckin() {
  if (checking.value) return
  checking.value = true
  try {
    await checkin()
    ElMessage.success('打卡成功，动起来就是赢！')
    loadCalendar()
  } catch {
    /* 错误已统一提示 */
  } finally {
    checking.value = false
  }
}

function onMonthChange() {
  loadCalendar()
}

/* ================= 领券中心 ================= */
const templates = ref([])
const tplLoading = ref(false)
const claimingId = ref('')

async function loadTemplates() {
  tplLoading.value = true
  try {
    const data = await couponTemplates()
    templates.value = Array.isArray(data) ? data : data?.list || []
    tplLoaded.value = true
  } catch {
    templates.value = []
  } finally {
    tplLoading.value = false
  }
}

async function claim(t) {
  if (claimingId.value) return
  claimingId.value = String(t.id)
  try {
    await claimCoupon(t.id)
    ElMessage.success('领取成功，稍后在我的卡券查看')
  } catch {
    /* 错误已统一提示 */
  } finally {
    claimingId.value = ''
  }
}

function tplRemain(t) {
  const remain = Number(t.remainStock)
  return Number.isFinite(remain) ? remain : null
}

function stockPct(t) {
  const remain = tplRemain(t)
  const total = Number(t.totalStock)
  if (remain == null || !Number.isFinite(total) || total <= 0) return 0
  return Math.max(0, Math.min(100, Math.round((remain / total) * 100)))
}

/* ================= 我的卡券 ================= */
const coupons = ref([])
const couponListLoading = ref(false)

async function loadMyCoupons() {
  couponListLoading.value = true
  try {
    const data = await myCoupons()
    coupons.value = Array.isArray(data) ? data : data?.list || []
    mineLoaded.value = true
  } catch {
    coupons.value = []
  } finally {
    couponListLoading.value = false
  }
}

function couponTitle(c) {
  return c?.template?.title || c?.title || '优惠券'
}

function couponTpl(c) {
  return c?.template || c
}

function couponCls(status) {
  return { 0: 'st-done', 1: 'st-used', 2: 'st-expired', 3: 'st-locked' }[Number(status)] || 'st-used'
}

const calLoaded = ref(false)
const tplLoaded = ref(false)
const mineLoaded = ref(false)

function onTabChange(tab) {
  if (tab === 'checkin' && !calLoaded.value) loadCalendar()
  if (tab === 'coupons' && !tplLoaded.value) loadTemplates()
  if (tab === 'mine' && !mineLoaded.value) loadMyCoupons()
}

onMounted(() => {
  loadProfile()
  if (activeTab.value === 'checkin') loadCalendar()
})
</script>

<template>
  <div class="profile">
    <div class="profile-grid">
      <!-- ================= 左列：黑金会员通行证 + 资料编辑 ================= -->
      <aside class="left-col">
        <div class="member-pass court-lines fv-noise">
          <div class="pass-head">
            <span class="pass-brand fv-mono">FITVENUE PASS</span>
            <span class="pass-tier" :class="creditTier.cls">
              <ShieldCheck :size="12" :stroke-width="2.1" aria-hidden="true" />
              {{ creditTier.label }}
            </span>
          </div>

          <div class="pass-body">
            <div class="me-avatar">{{ (profileForm.nickname || userStore.displayName || '用').slice(0, 1) }}</div>
            <div class="me-info">
              <div class="me-name">{{ profileForm.nickname || userStore.displayName || '未设置昵称' }}</div>
              <div class="me-username fv-mono">@{{ userStore.userInfo?.username || '-' }}</div>
            </div>
            <div class="credit-ring" title="信用分（低于 60 不可发起拼场）">
              <svg viewBox="0 0 60 60" aria-hidden="true">
                <circle class="cr-bg" cx="30" cy="30" :r="RING_R" />
                <circle
                  class="cr-fg"
                  cx="30"
                  cy="30"
                  :r="RING_R"
                  :stroke-dasharray="RING_C"
                  :stroke-dashoffset="creditOffset"
                />
              </svg>
              <span class="cr-val fv-mono">{{ creditNum ?? '-' }}</span>
            </div>
          </div>

          <div class="pass-foot">
            <span>信用分 ≥ 60 可发起拼场 · 核销完成 +1</span>
          </div>
        </div>

        <div class="me-card fv-card">
          <div class="me-form-title">
            <PencilLine :size="15" :stroke-width="1.9" aria-hidden="true" />
            编辑个人资料
          </div>
          <div v-if="profileLoading" class="me-skel">
            <div class="sk-line fv-skeleton w60"></div>
            <div class="sk-line fv-skeleton w90"></div>
            <div class="sk-line fv-skeleton w50"></div>
          </div>
          <el-form v-else label-position="top" class="me-form">
            <el-form-item label="昵称">
              <el-input v-model="profileForm.nickname" maxlength="32" placeholder="昵称" />
            </el-form-item>
            <el-form-item label="头像 URL">
              <el-input v-model="profileForm.avatar" placeholder="头像图片 URL" clearable />
            </el-form-item>
            <el-form-item label="性别">
              <el-radio-group v-model="profileForm.gender">
                <el-radio v-for="g in GENDER_OPTIONS" :key="g.value" :value="g.value">{{ g.label }}</el-radio>
              </el-radio-group>
            </el-form-item>
            <el-button type="primary" class="save-btn" :loading="saving" @click="saveProfile">保存修改</el-button>
          </el-form>
        </div>
      </aside>

      <!-- ================= 右列：打卡热力矩阵 / 领券 / 卡券 ================= -->
      <section class="me-right">
        <div class="seg-tabs" role="tablist">
          <button
            v-for="t in [
              { key: 'checkin', label: '运动打卡', icon: Calendar },
              { key: 'coupons', label: '领券中心', icon: Gift },
              { key: 'mine', label: '我的卡券', icon: Wallet }
            ]"
            :key="t.key"
            type="button"
            role="tab"
            :aria-selected="activeTab === t.key"
            class="seg-tab"
            :class="{ on: activeTab === t.key }"
            @click="((activeTab = t.key), onTabChange(t.key))"
          >
            <component :is="t.icon" :size="15" :stroke-width="1.9" aria-hidden="true" />
            {{ t.label }}
          </button>
        </div>

        <div class="tab-panel fv-card">
          <!-- ============ BitMap 运动打卡热力矩阵 ============ -->
          <div v-show="activeTab === 'checkin'" class="checkin-body">
            <div class="checkin-bar">
              <el-date-picker
                v-model="month"
                type="month"
                value-format="YYYY-MM"
                :clearable="false"
                style="width: 140px"
                @change="onMonthChange"
              />
              <button type="button" class="checkin-btn" :disabled="checking || checkedToday" @click="doCheckin">
                <CheckCircle2 v-if="checkedToday" :size="16" :stroke-width="2.1" aria-hidden="true" />
                <Zap v-else :size="16" :stroke-width="2.1" aria-hidden="true" />
                {{ checking ? '打卡中…' : checkedToday ? '今日已完成打卡' : '立即打卡' }}
              </button>
              <div class="stats-chips">
                <span class="stat-chip">
                  <Calendar :size="13" :stroke-width="1.9" aria-hidden="true" />
                  本月 <b class="fv-mono">{{ calData.daySet.size }}</b> 天
                </span>
                <span class="stat-chip">
                  <Award :size="13" :stroke-width="1.9" aria-hidden="true" />
                  累计 <b class="fv-mono">{{ calData.total }}</b> 天
                </span>
                <span class="stat-chip hot">
                  <Flame :size="13" :stroke-width="2" aria-hidden="true" />
                  连续 <b class="fv-mono">{{ calData.streak }}</b> 天
                </span>
              </div>
            </div>

            <div class="heatmap-shell">
              <div v-if="calLoading" class="cal-grid sk-cal">
                <div v-for="i in 35" :key="i" class="cal-cell sk-cell fv-skeleton"></div>
              </div>
              <div v-else class="cal-grid">
                <div v-for="w in WEEK_HEADERS" :key="w" class="cal-head">{{ w }}</div>
                <template v-for="cell in calCells" :key="cell.key">
                  <div v-if="cell.blank" class="cal-cell blank" />
                  <div
                    v-else
                    class="cal-cell"
                    :class="{ checked: cell.checked, today: cell.today }"
                    :title="cell.checked ? `${month}-${String(cell.day).padStart(2, '0')} 已打卡` : undefined"
                  >
                    <span class="dot fv-mono">{{ cell.day }}</span>
                    <span v-if="cell.checked" class="mark" aria-hidden="true">
                      <Check :size="10" :stroke-width="3" />
                    </span>
                  </div>
                </template>
              </div>
            </div>
          </div>

          <!-- ============ 领券中心 ============ -->
          <div v-show="activeTab === 'coupons'" class="tpl-wrap">
            <div v-if="tplLoading" class="tpl-grid">
              <div v-for="i in 4" :key="i" class="ticket fv-ticket">
                <div class="t-left">
                  <div class="sk-line fv-skeleton w60"></div>
                  <div class="sk-line fv-skeleton w80"></div>
                </div>
                <div class="t-right">
                  <div class="sk-line fv-skeleton w50"></div>
                  <div class="sk-line fv-skeleton w90"></div>
                  <div class="sk-line fv-skeleton w40"></div>
                </div>
              </div>
            </div>
            <template v-else>
              <div v-if="templates.length" class="tpl-grid">
                <div
                  v-for="(t, i) in templates"
                  :key="t.id"
                  v-reveal="(i % 3) * 50"
                  class="ticket fv-ticket"
                  :class="{ out: tplRemain(t) != null && tplRemain(t) <= 0 }"
                >
                  <span class="tear-line"></span>
                  <div class="t-left">
                    <div class="face fv-mono">{{ couponFace(t).main }}</div>
                    <div class="threshold">{{ couponFace(t).sub }}</div>
                  </div>
                  <div class="t-right">
                    <div class="c-title">{{ t.title || '优惠券' }}</div>
                    <div class="c-meta fv-mono">
                      有效期 {{ (t.startTime || '').slice(0, 10) }} ~ {{ (t.endTime || '').slice(0, 10) }}
                    </div>
                    <div class="stock-wrap">
                      <div class="c-meta fv-mono">
                        剩余
                        <template v-if="tplRemain(t) != null">{{ tplRemain(t) }} / {{ t.totalStock ?? '-' }}</template>
                        <template v-else>-</template>
                      </div>
                      <div v-if="tplRemain(t) != null && t.totalStock" class="stock-bar">
                        <div class="stock-fill" :style="{ width: stockPct(t) + '%' }"></div>
                      </div>
                    </div>
                    <div class="c-actions">
                      <button
                        type="button"
                        class="claim-btn"
                        :disabled="claimingId === String(t.id) || (tplRemain(t) != null && tplRemain(t) <= 0)"
                        @click="claim(t)"
                      >
                        {{
                          tplRemain(t) != null && tplRemain(t) <= 0
                            ? '已抢光'
                            : claimingId === String(t.id)
                              ? '领取中…'
                              : '立即抢券'
                        }}
                      </button>
                    </div>
                  </div>
                </div>
              </div>
              <EmptyState v-else icon="ticket" title="暂无可领的优惠券" description="欢迎常回来关注秒杀活动" />
            </template>
          </div>

          <!-- ============ 我的卡券 ============ -->
          <div v-show="activeTab === 'mine'" class="mine-wrap">
            <div v-if="couponListLoading" class="tpl-grid">
              <div v-for="i in 4" :key="i" class="ticket fv-ticket">
                <div class="t-left mine">
                  <div class="sk-line fv-skeleton w60"></div>
                  <div class="sk-line fv-skeleton w80"></div>
                </div>
                <div class="t-right">
                  <div class="sk-line fv-skeleton w50"></div>
                  <div class="sk-line fv-skeleton w90"></div>
                  <div class="sk-line fv-skeleton w40"></div>
                </div>
              </div>
            </div>
            <template v-else>
              <div v-if="coupons.length" class="tpl-grid">
                <div
                  v-for="(c, i) in coupons"
                  :key="c.id"
                  v-reveal="(i % 3) * 50"
                  class="ticket fv-ticket mine"
                  :class="{ used: Number(c.status) !== 0 }"
                >
                  <span class="tear-line"></span>
                  <div class="t-left mine">
                    <div class="face fv-mono">{{ couponFace(couponTpl(c)).main }}</div>
                    <div class="threshold">{{ couponFace(couponTpl(c)).sub }}</div>
                  </div>
                  <div class="t-right">
                    <div class="c-title">
                      <span>{{ couponTitle(c) }}</span>
                      <span class="st-chip" :class="couponCls(c.status)">
                        {{ COUPON_STATUS_MAP[c.status] ?? c.status }}
                      </span>
                    </div>
                    <div class="c-meta fv-mono">领取：{{ dateTimeShort(c.receivedAt) || '-' }}</div>
                    <div v-if="Number(c.status) === 1" class="c-meta fv-mono">
                      使用：{{ dateTimeShort(c.usedAt) || '-' }}
                    </div>
                    <div v-if="Number(c.status) === 3" class="c-meta">该券正在下单中，取消订单后自动退回</div>
                  </div>
                </div>
              </div>
              <EmptyState v-else icon="ticket" title="还没有卡券" description="去领券中心秒杀一张运动券吧">
                <button type="button" class="claim-btn" @click="activeTab = 'coupons'; loadTemplates()">去领券</button>
              </EmptyState>
            </template>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.profile-grid {
  display: grid;
  grid-template-columns: 344px minmax(0, 1fr);
  gap: 18px;
  align-items: start;
}

@media (max-width: 960px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }
}

.left-col {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

/* 墨蓝黑金会员通行证 */
.member-pass {
  border-radius: var(--fv-radius-lg);
  padding: 20px;
  background: var(--fv-member-pass-grad);
  color: var(--fv-on-dark);
  border: 1px solid var(--fv-gold-border);
  box-shadow: var(--fv-shadow-lg), var(--fv-glass-highlight);
}

.pass-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 16px;
}

.pass-brand {
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.14em;
  color: var(--fv-gold-soft);
}

.pass-tier {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 2px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
}

.pass-tier.gold {
  color: var(--fv-gold-soft);
  background: var(--fv-gold-tint);
  border: 1px solid var(--fv-gold-border);
}

.pass-tier.good {
  color: var(--fv-green-bright);
  background: var(--fv-green-tint);
  border: 1px solid var(--fv-green-border);
}

.pass-tier.warn {
  color: var(--fv-red);
  background: var(--fv-red-tint);
  border: 1px solid var(--fv-red-border);
}

.pass-tier.mid {
  color: var(--fv-on-dark-muted);
  background: rgba(255, 255, 255, 0.1);
}

.pass-body {
  display: flex;
  align-items: center;
  gap: 14px;
}

.me-avatar {
  width: 54px;
  height: 54px;
  border-radius: 50%;
  background: var(--fv-primary-grad);
  box-shadow: var(--fv-shadow-primary-sm);
  color: var(--fv-on-brand);
  font-size: 22px;
  font-weight: 800;
  text-transform: uppercase;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.me-info {
  flex: 1;
  min-width: 0;
}

.me-name {
  font-size: 17px;
  font-weight: 800;
  color: var(--fv-on-dark);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.me-username {
  margin-top: 2px;
  font-size: 12px;
  color: var(--fv-on-dark-soft);
}

.credit-ring {
  position: relative;
  width: 56px;
  height: 56px;
  flex-shrink: 0;
}

.credit-ring svg {
  width: 100%;
  height: 100%;
  transform: rotate(-90deg);
}

.cr-bg {
  fill: none;
  stroke: rgba(255, 255, 255, 0.14);
  stroke-width: 5;
}

.cr-fg {
  fill: none;
  stroke: var(--fv-gold-soft);
  stroke-width: 5;
  stroke-linecap: round;
  transition: stroke-dashoffset 0.6s var(--fv-ease);
}

.cr-val {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  font-weight: 800;
  color: var(--fv-gold-soft);
}

.pass-foot {
  margin-top: 16px;
  padding-top: 10px;
  border-top: 1px solid rgba(255, 255, 255, 0.12);
  font-size: 11.5px;
  color: var(--fv-on-dark-soft);
}

.me-card {
  padding: 20px 22px 22px;
}

.me-form-title {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 14px;
  font-weight: 750;
  color: var(--fv-text);
  margin-bottom: 14px;
}

.me-skel {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 6px 0;
}

.save-btn {
  width: 100%;
  border-radius: var(--fv-radius);
  font-weight: 700;
  box-shadow: var(--fv-shadow-primary-sm);
}

/* 右侧面板：局部同步打孔缺口色为卡片表面 */
.tab-panel {
  padding: 20px 22px 24px;
  min-height: 440px;
  --fv-ticket-notch: var(--fv-surface);
}

/* Apple Fitness / Keep 风格打卡矩阵 */
.checkin-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 20px;
}

.checkin-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 40px;
  padding: 0 22px;
  border: none;
  border-radius: var(--fv-radius);
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  font-family: inherit;
  font-size: 14px;
  font-weight: 750;
  cursor: pointer;
  box-shadow: var(--fv-glass-highlight), var(--fv-shadow-primary-sm);
  transition: transform var(--fv-trans-fast), filter var(--fv-trans-fast), opacity var(--fv-trans-fast);
}

.checkin-btn:hover:not(:disabled) {
  transform: translateY(-1px);
  filter: brightness(1.06);
}

.checkin-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.stats-chips {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-left: auto;
}

.stat-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 12px;
  border-radius: 999px;
  font-size: 12px;
  color: var(--fv-text-2);
  background: var(--fv-bg-soft);
  border: 1px solid var(--fv-border);
}

.stat-chip b {
  font-size: 14px;
  font-weight: 800;
  color: var(--fv-text);
}

.stat-chip.hot {
  color: var(--fv-primary);
  background: var(--fv-primary-tint);
  border-color: var(--fv-primary-tint-border);
}

.stat-chip.hot b {
  color: var(--fv-primary);
}

.heatmap-shell {
  padding: 18px 14px;
  border-radius: var(--fv-radius-lg);
  background: var(--fv-surface-2);
  border: 1px solid var(--fv-border);
}

.cal-grid {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 8px;
  max-width: 540px;
  margin: 0 auto;
}

.cal-head {
  text-align: center;
  color: var(--fv-text-3);
  font-size: 12px;
  font-weight: 650;
  padding: 2px 0 6px;
}

.cal-cell {
  position: relative;
  aspect-ratio: 1 / 1;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 12px;
}

.cal-cell .dot {
  width: 78%;
  max-width: 46px;
  aspect-ratio: 1 / 1;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13.5px;
  font-weight: 700;
  color: var(--fv-text-2);
  background: var(--fv-surface);
  border: 1px solid var(--fv-border);
  transition: all var(--fv-trans-fast);
}

.cal-cell.checked .dot {
  background: var(--fv-primary-grad);
  border-color: transparent;
  color: var(--fv-on-brand);
  box-shadow: var(--fv-glass-highlight), var(--fv-shadow-primary-sm);
}

.cal-cell .mark {
  position: absolute;
  top: 2px;
  right: 2px;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  background: var(--fv-green);
  color: var(--fv-on-brand);
  display: flex;
  align-items: center;
  justify-content: center;
  border: 2px solid var(--fv-surface-2);
}

.cal-cell.today::before {
  content: '';
  position: absolute;
  inset: -2px;
  border-radius: 14px;
  border: 2px solid var(--fv-primary);
  pointer-events: none;
}

.sk-cal .sk-cell {
  border-radius: 12px;
}

@media (max-width: 560px) {
  .cal-grid {
    gap: 5px;
  }
  .cal-cell .dot {
    font-size: 12px;
    border-radius: 9px;
  }
}

/* 票根式优惠券 */
.tpl-wrap,
.mine-wrap {
  min-height: 240px;
}

.tpl-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(310px, 1fr));
  gap: 16px;
}

.ticket {
  display: flex;
  align-items: stretch;
}

.tear-line {
  left: 112px;
}

.ticket .t-left {
  width: 112px;
  flex-shrink: 0;
  border-radius: 11px 0 0 11px;
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 16px 8px;
  gap: 4px;
}

.ticket .t-left.mine {
  background: var(--fv-member-pass-grad);
}

.ticket .t-left .face {
  font-size: 21px;
  font-weight: 850;
  letter-spacing: -0.02em;
  line-height: 1.2;
}

.ticket .t-left .threshold {
  font-size: 11px;
  opacity: 0.86;
}

.ticket .t-right {
  flex: 1;
  min-width: 0;
  padding: 13px 16px 13px 18px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.c-title {
  font-size: 14.5px;
  font-weight: 700;
  color: var(--fv-text);
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.c-meta {
  color: var(--fv-text-3);
  font-size: 12px;
  line-height: 1.6;
}

.stock-wrap {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: 2px;
}

.stock-bar {
  height: 5px;
  border-radius: 999px;
  background: var(--fv-bg-soft);
  overflow: hidden;
}

.stock-fill {
  height: 100%;
  border-radius: 999px;
  background: var(--fv-primary-grad);
}

.c-actions {
  margin-top: 8px;
  display: flex;
  justify-content: flex-end;
}

.claim-btn {
  height: 32px;
  padding: 0 18px;
  border: none;
  border-radius: 999px;
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: var(--fv-shadow-primary-sm);
  transition: transform var(--fv-trans-fast), filter var(--fv-trans-fast), opacity var(--fv-trans-fast);
}

.claim-btn:hover:not(:disabled) {
  transform: translateY(-1px);
  filter: brightness(1.06);
}

.claim-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
  box-shadow: none;
}

.ticket.out,
.ticket.mine.used {
  filter: grayscale(0.5);
  opacity: 0.74;
}

.st-chip {
  padding: 1px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  white-space: nowrap;
}

.st-chip.st-done {
  color: var(--fv-green);
  background: var(--fv-green-tint);
  border: 1px solid var(--fv-green-border);
}

.st-chip.st-used {
  color: var(--fv-text-3);
  background: var(--fv-bg-soft);
  border: 1px solid var(--fv-border);
}

.st-chip.st-expired {
  color: var(--fv-red);
  background: var(--fv-red-tint);
  border: 1px solid var(--fv-red-border);
}

.st-chip.st-locked {
  color: var(--fv-primary);
  background: var(--fv-primary-tint);
  border: 1px solid var(--fv-primary-tint-border);
}

@media (max-width: 420px) {
  .tpl-grid {
    grid-template-columns: 1fr;
  }
}
</style>
