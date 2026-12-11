<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Calendar, Check, Clock, MapPin, MessageSquare, Ticket, Users, Zap } from 'lucide-vue-next'
import { courtSlots, reviewPage, venueCourts, venueDetail } from '../api/venue'
import { createOrder, resolveCreatedOrder } from '../api/order'
import { usableCoupons } from '../api/coupon'
import PayDialog from '../components/PayDialog.vue'
import EmptyState from '../components/EmptyState.vue'
import SportEmblem from '../components/SportEmblem.vue'
import { useUserStore } from '../stores/user'
import { SPORT_LABELS, sportTheme } from '../utils/view'
import {
  centsToYuan,
  couponDesc,
  couponDiscountCents,
  dateTimeShort,
  fmtDate,
  SLOT_STATUS_TEXT,
  sportName,
  tagsToArray,
  timeShort,
  uuid
} from '../utils/format'

const route = useRoute()
const router = useRouter()
const user = useUserStore()
const venueId = computed(() => route.params.id)

/* ---------- 场馆信息与场地 ---------- */
const venue = ref(null)
const courts = ref([])
const loading = ref(false)
const activeCourt = ref('')

async function loadBase() {
  loading.value = true
  try {
    venue.value = await venueDetail(venueId.value)
  } catch {
    venue.value = null
  } finally {
    loading.value = false
  }
  try {
    courts.value = (await venueCourts(venueId.value)) || []
    activeCourt.value = courts.value.length ? String(courts.value[0].id) : ''
  } catch {
    courts.value = []
    activeCourt.value = ''
  }
}

const venueTags = computed(() => tagsToArray(venue.value?.tags))
const venueSport = computed(() => sportTheme(venue.value?.tags, venue.value?.name))
const venueSportLabel = computed(() => SPORT_LABELS[venueSport.value] || SPORT_LABELS.default)

/* ---------- 日期与时段 ---------- */
const date = ref(fmtDate(new Date()))
const slots = ref([])
const slotLoading = ref(false)

const DATE_LIMIT_DAYS = 13

function disabledDate(d) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const start = today.getTime()
  const end = start + DATE_LIMIT_DAYS * 24 * 3600 * 1000
  return d.getTime() < start || d.getTime() > end
}

const shortcuts = [
  { text: '今天', value: () => new Date() },
  {
    text: '明天',
    value: () => {
      const d = new Date()
      d.setDate(d.getDate() + 1)
      return d
    }
  },
  {
    text: '后天',
    value: () => {
      const d = new Date()
      d.setDate(d.getDate() + 2)
      return d
    }
  }
]

const dateChips = computed(() => {
  const list = []
  const names = ['今天', '明天', '后天']
  for (let i = 0; i < 3; i++) {
    const d = new Date()
    d.setDate(d.getDate() + i)
    const week = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()]
    list.push({ value: fmtDate(d), name: names[i], week: i === 0 ? week : `${d.getMonth() + 1}/${d.getDate()}` })
  }
  return list
})

async function loadSlots() {
  if (!activeCourt.value || !date.value) {
    slots.value = []
    return
  }
  slotLoading.value = true
  try {
    slots.value = (await courtSlots(activeCourt.value, date.value)) || []
  } catch {
    slots.value = []
  } finally {
    slotLoading.value = false
  }
}

watch([activeCourt, date], loadSlots)
watch(date, () => {
  selectedSlots.value = []
})

/* ---------- 时段多选 ---------- */
const selectedSlots = ref([])

watch(venueId, () => {
  selectedSlots.value = []
  loadBase()
  loadReviews()
})

function slotClass(s) {
  return [`s${s.status}`, { selected: isSelected(s) }]
}

function isSelected(s) {
  return selectedSlots.value.some((x) => String(x.id) === String(s.id))
}

function slotTip(s) {
  if (s.status === 1) return '已被抢，等待支付（15 分钟内未支付将自动释放）'
  return SLOT_STATUS_TEXT[s.status] || ''
}

function toggleSlot(s) {
  if (Number(s.status) !== 0) return
  if (isSelected(s)) {
    selectedSlots.value = selectedSlots.value.filter((x) => String(x.id) !== String(s.id))
  } else {
    selectedSlots.value = [...selectedSlots.value, s]
  }
}

const totalCents = computed(() =>
  selectedSlots.value.reduce((sum, s) => sum + (Number(s.priceCents) || 0), 0)
)
const selectedDesc = computed(() =>
  selectedSlots.value
    .slice(0, 3)
    .map((s) => `${timeShort(s.startTime)}-${timeShort(s.endTime)}`)
    .join('、')
)

/* ---------- 优惠券 ---------- */
const usableList = ref([])
const couponId = ref(null)
const couponLoading = ref(false)
const chosenCoupon = computed(() => usableList.value.find((c) => String(c.id) === String(couponId.value)) || null)
const discountCents = computed(() =>
  chosenCoupon.value ? couponDiscountCents(chosenCoupon.value, totalCents.value) : 0
)

let usableSeq = 0
async function loadUsable() {
  const seq = ++usableSeq
  if (!user.isLogin || totalCents.value <= 0) {
    usableList.value = []
    return
  }
  couponLoading.value = true
  try {
    const data = await usableCoupons(totalCents.value)
    if (seq !== usableSeq) return
    usableList.value = Array.isArray(data) ? data : data?.list || []
  } catch {
    if (seq === usableSeq) usableList.value = []
  } finally {
    if (seq === usableSeq) couponLoading.value = false
  }
}

let usableTimer = null
watch(totalCents, () => {
  couponId.value = null
  clearTimeout(usableTimer)
  usableTimer = setTimeout(loadUsable, 300)
})

/* ---------- 下单（直订 / 发起拼场） ---------- */
const payVisible = ref(false)
const payOrderNo = ref('')
const payAmount = ref(null)
const lastOrderType = ref(1)
const submitting = ref(false)

const groupDialogVisible = ref(false)
const groupForm = reactive({ needNum: 2, title: '', note: '' })

function checkLogin() {
  if (user.isLogin) return true
  ElMessageBox.confirm('登录后才能预约，是否前往登录？', '提示', { type: 'warning' })
    .then(() => router.push({ path: '/login', query: { redirect: route.fullPath } }))
    .catch(() => {})
  return false
}

function buildBasePayload() {
  const payload = {
    slotIds: selectedSlots.value.map((s) => s.id),
    requestId: uuid()
  }
  if (couponId.value) payload.couponId = couponId.value
  return payload
}

async function openPay(created, type) {
  const { orderNo, payAmountCents } = await resolveCreatedOrder(created)
  if (!orderNo) {
    ElMessage.error('下单返回异常，请稍后重试')
    loadSlots()
    return
  }
  lastOrderType.value = type
  payOrderNo.value = orderNo
  payAmount.value = payAmountCents
  payVisible.value = true
}

async function submitDirect() {
  if (!selectedSlots.value.length) {
    ElMessage.warning('请先选择时段')
    return
  }
  if (!checkLogin()) return
  submitting.value = true
  try {
    const created = await createOrder({ type: 1, ...buildBasePayload() })
    await openPay(created, 1)
  } catch {
    loadSlots()
  } finally {
    submitting.value = false
  }
}

function openGroupDialog() {
  if (!selectedSlots.value.length) {
    ElMessage.warning('请先选择时段')
    return
  }
  if (!checkLogin()) return
  groupDialogVisible.value = true
}

async function submitGroup() {
  if (!groupForm.title.trim()) {
    ElMessage.warning('请填写拼场标题')
    return
  }
  if (Number(groupForm.needNum) < 2) {
    ElMessage.warning('成团人数至少 2 人（含发起人）')
    return
  }
  submitting.value = true
  try {
    const created = await createOrder({
      type: 2,
      needNum: Number(groupForm.needNum),
      title: groupForm.title.trim(),
      note: groupForm.note.trim(),
      ...buildBasePayload()
    })
    groupDialogVisible.value = false
    await openPay(created, 2)
  } catch {
    loadSlots()
  } finally {
    submitting.value = false
  }
}

function onPaySuccess() {
  ElMessage.success('支付成功')
  const type = lastOrderType.value
  selectedSlots.value = []
  loadSlots()
  if (type === 2) {
    ElMessage.success('发起成功，等待其他小伙伴加入')
    router.push('/groups')
  } else {
    router.push('/my-orders')
  }
}

function onPayCancel() {
  ElMessage.info('已暂不支付，15 分钟内未支付将自动释放所选时段')
  loadSlots()
}

/* ---------- 用户评价 ---------- */
const reviews = ref([])
const reviewTotal = ref(0)
const reviewCurrent = ref(1)
const reviewLoading = ref(false)

async function loadReviews(page = 1) {
  reviewLoading.value = true
  try {
    const res = await reviewPage(venueId.value, { current: page, size: 5 })
    reviews.value = res.list || []
    reviewTotal.value = Number(res.total) || 0
    reviewCurrent.value = page
  } catch {
    reviews.value = []
    reviewTotal.value = 0
  } finally {
    reviewLoading.value = false
  }
}

onMounted(() => {
  loadBase()
  loadReviews()
})
</script>

<template>
  <div class="venue-detail">
    <!-- 首次加载骨架 -->
    <template v-if="!venue && loading">
      <div class="head fv-card sk-head">
        <div class="fv-skeleton sk-cover"></div>
        <div class="sk-info">
          <div class="fv-skeleton sk-line w40"></div>
          <div class="fv-skeleton sk-line w60"></div>
          <div class="fv-skeleton sk-line w90"></div>
        </div>
      </div>
      <div class="booking fv-card">
        <div class="sk-grid">
          <div v-for="i in 12" :key="i" class="fv-skeleton sk-slot"></div>
        </div>
      </div>
    </template>

    <template v-else-if="venue">
      <!-- ================= 赛事海报级场馆头部舱 ================= -->
      <section class="head fv-card">
        <div class="cover court-art court-lines fv-noise" :class="venueSport">
          <img
            v-if="venue.cover"
            :src="venue.cover"
            :alt="venue.name"
            @error="(e) => (e.target.style.display = 'none')"
          />
          <SportEmblem class="cover-emblem" :sport="venueSport" />
          <div class="cover-badges">
            <span class="open-badge" :class="{ off: venue.status !== 1 }">
              <i class="status-dot" aria-hidden="true"></i>
              {{ venue.status === 1 ? '营业中' : '已下架' }}
            </span>
            <span class="sport-pill">{{ venueSportLabel }}</span>
          </div>
        </div>

        <div class="info">
          <h1 class="name">{{ venue.name }}</h1>
          <div class="score-line">
            <el-rate :model-value="Number(venue.avgScore) || 0" disabled allow-half />
            <span class="score fv-mono">
              {{ Number(venue.avgScore) > 0 ? Number(venue.avgScore).toFixed(1) + ' 分' : '暂无评分' }}
            </span>
          </div>
          <div class="meta-row">
            <span class="meta">
              <MapPin :size="14" :stroke-width="1.9" class="mi" aria-hidden="true" />
              {{ venue.city }} {{ venue.address }}
            </span>
            <span class="meta fv-mono">
              <Clock :size="14" :stroke-width="1.9" class="mi" aria-hidden="true" />
              {{ timeShort(venue.openTime) }} – {{ timeShort(venue.closeTime) }}
            </span>
          </div>
          <div class="tags">
            <span v-for="t in venueTags" :key="t" class="tag">{{ t }}</span>
          </div>
          <p v-if="venue.intro" class="intro">{{ venue.intro }}</p>
        </div>

        <div class="price-card fv-ring">
          <div class="pc-label">基础挂牌价</div>
          <div class="pc-val fv-mono"><span>¥</span>{{ centsToYuan(venue.basePriceCents) }}</div>
          <div class="pc-unit">/小时起 · 高峰时段动态定价</div>
        </div>
      </section>

      <!-- ================= 影院选座级预约舱 ================= -->
      <section class="booking fv-card">
        <div class="date-row">
          <div class="chips">
            <button
              v-for="c in dateChips"
              :key="c.value"
              type="button"
              class="chip"
              :class="{ on: date === c.value }"
              :aria-pressed="date === c.value"
              @click="date = c.value"
            >
              <span class="chip-name">{{ c.name }}</span>
              <span class="chip-meta fv-mono">{{ c.week }}</span>
            </button>
            <el-date-picker
              v-model="date"
              type="date"
              value-format="YYYY-MM-DD"
              :clearable="false"
              :disabled-date="disabledDate"
              :shortcuts="shortcuts"
              placeholder="更多日期"
              class="more-date"
            >
              <template #prefix>
                <Calendar :size="14" :stroke-width="1.9" aria-hidden="true" />
              </template>
            </el-date-picker>
          </div>
          <span class="date-tip">开放未来 14 天（含今日）实时库存</span>
        </div>

        <div v-if="courts.length" class="court-seg" role="group" aria-label="切换场地">
          <button
            v-for="c in courts"
            :key="c.id"
            type="button"
            class="court-tab"
            :class="{ on: activeCourt === String(c.id) }"
            :aria-pressed="activeCourt === String(c.id)"
            @click="activeCourt = String(c.id)"
          >
            {{ c.name }}<em>· {{ sportName(c.sportType) }}</em>
          </button>
        </div>

        <div class="legend">
          <span><i class="lg lg-free"></i>可约</span>
          <span><i class="lg lg-sel"></i>已选</span>
          <span><i class="lg lg-lock"></i>锁场支付中</span>
          <span><i class="lg lg-booked"></i>已约满</span>
          <span><i class="lg lg-off"></i>不可约</span>
        </div>

        <div class="slots">
          <template v-if="slotLoading">
            <div v-for="i in 12" :key="'sk' + i" class="slot sk fv-skeleton"></div>
          </template>
          <template v-else-if="slots.length">
            <el-tooltip
              v-for="s in slots"
              :key="s.id"
              :content="slotTip(s)"
              :disabled="Number(s.status) === 0"
              placement="top"
            >
              <div
                class="slot"
                :class="slotClass(s)"
                role="button"
                :tabindex="Number(s.status) === 0 ? 0 : -1"
                :aria-disabled="Number(s.status) !== 0"
                :aria-label="`${timeShort(s.startTime)}-${timeShort(s.endTime)} ${SLOT_STATUS_TEXT[s.status] || ''}`"
                @click="toggleSlot(s)"
                @keydown.enter.prevent="toggleSlot(s)"
                @keydown.space.prevent="toggleSlot(s)"
              >
                <span v-if="isSelected(s)" class="check" aria-hidden="true">
                  <Check :size="12" :stroke-width="3" />
                </span>
                <div class="t fv-mono">{{ timeShort(s.startTime) }}–{{ timeShort(s.endTime) }}</div>
                <div class="p fv-mono">¥{{ centsToYuan(s.priceCents) }}</div>
                <div class="st">
                  <i v-if="Number(s.status) === 0 && !isSelected(s)" class="st-dot" aria-hidden="true"></i>
                  {{ isSelected(s) ? '已锁定席位' : SLOT_STATUS_TEXT[s.status] || '-' }}
                </div>
              </div>
            </el-tooltip>
          </template>
          <div v-else class="slot-empty">该场地当日暂无可售时段</div>
        </div>
      </section>

      <!-- ================= 用户评价 ================= -->
      <section class="reviews fv-card">
        <div class="rv-head">
          <h2 class="rv-title">
            <MessageSquare :size="17" :stroke-width="1.9" class="rv-ic" aria-hidden="true" />
            用户评价
          </h2>
          <span class="rv-count fv-mono">{{ reviewTotal }} 条</span>
        </div>
        <div v-if="reviewLoading" class="rv-skel">
          <div v-for="i in 3" :key="i" class="rv-sk-item">
            <div class="fv-skeleton sk-line w40"></div>
            <div class="fv-skeleton sk-line w90"></div>
          </div>
        </div>
        <ul v-else-if="reviews.length" class="rv-list">
          <li v-for="r in reviews" :key="r.id" class="rv-item">
            <div class="rv-meta">
              <span class="rv-avatar" aria-hidden="true">#</span>
              <span class="rv-user fv-mono">球友 #{{ r.userId }}</span>
              <el-rate :model-value="Number(r.score) || 0" disabled size="small" />
              <span class="rv-time fv-mono">{{ dateTimeShort(r.createdAt) }}</span>
            </div>
            <p class="rv-content">{{ r.content || '该用户没有填写评价内容' }}</p>
          </li>
        </ul>
        <EmptyState v-else icon="comment" title="还没有评价" description="预约核销后即可发表第一条体验评价" />
        <div v-if="reviewTotal > 5" class="rv-page">
          <el-pagination
            layout="prev, pager, next"
            :total="reviewTotal"
            :page-size="5"
            :current-page="reviewCurrent"
            @current-change="loadReviews"
          />
        </div>
      </section>

      <!-- ================= 悬浮毛玻璃结算底栏 ================= -->
      <div class="bar fv-glass">
        <div class="bar-inner">
          <div class="selected-info">
            <template v-if="selectedSlots.length">
              <span class="sel-count">已选 <b class="fv-mono">{{ selectedSlots.length }}</b> 个时段</span>
              <span class="sel-desc fv-mono" :title="selectedDesc">
                {{ selectedDesc }}{{ selectedSlots.length > 3 ? '…' : '' }}
              </span>
            </template>
            <span v-else class="sel-hint">点击上方可约时段开始选场</span>

            <span class="total-wrap">
              <span class="total-label">实付</span>
              <span class="total fv-mono">
                ¥{{ centsToYuan(Math.max(totalCents - discountCents, 0)) }}
              </span>
              <span v-if="discountCents > 0" class="after fv-mono">
                券省 ¥{{ centsToYuan(discountCents) }}
              </span>
            </span>
          </div>

          <div class="bar-actions">
            <div class="coupon-select-wrap">
              <Ticket :size="14" :stroke-width="1.9" class="coupon-ic" aria-hidden="true" />
              <el-select
                v-model="couponId"
                placeholder="选择可用优惠券"
                clearable
                :loading="couponLoading"
                class="coupon-select"
              >
                <el-option v-for="c in usableList" :key="c.id" :label="couponDesc(c)" :value="c.id" />
              </el-select>
            </div>
            <button type="button" class="bar-btn ghost" :disabled="!selectedSlots.length" @click="openGroupDialog">
              <Users :size="15" :stroke-width="2" aria-hidden="true" />
              发起拼场
            </button>
            <button
              type="button"
              class="bar-btn primary"
              :disabled="!selectedSlots.length || submitting"
              @click="submitDirect"
            >
              <Zap :size="15" :stroke-width="2.1" aria-hidden="true" />
              {{ submitting ? '抢场中…' : '立即抢场' }}
            </button>
          </div>
        </div>
      </div>
    </template>

    <EmptyState
      v-else-if="!loading"
      icon="venue"
      title="场馆不存在或已下架"
      description="该场馆可能已被移出上架列表，去逛逛其他热门场馆吧"
    >
      <button type="button" class="btn primary" @click="router.push('/')">返回首页</button>
    </EmptyState>

    <!-- 发起拼场弹窗 -->
    <el-dialog v-model="groupDialogVisible" title="发起拼场招募" width="min(480px, 92vw)">
      <el-form label-width="80px">
        <el-form-item label="成团人数" required>
          <el-input-number v-model="groupForm.needNum" :min="2" :max="20" />
          <span class="form-tip">含发起人，至少 2 人；团员各自支付 AA 份额</span>
        </el-form-item>
        <el-form-item label="标题" required>
          <el-input v-model="groupForm.title" maxlength="64" show-word-limit placeholder="如：周六下午羽毛球 3 缺 1" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input
            v-model="groupForm.note"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="水平要求、AA 说明等（选填）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="groupDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitGroup">提交并支付</el-button>
      </template>
    </el-dialog>

    <!-- 模拟支付 -->
    <PayDialog
      v-model="payVisible"
      :order-no="payOrderNo"
      :amount-cents="payAmount"
      @success="onPaySuccess"
      @cancel="onPayCancel"
    />
  </div>
</template>

<style scoped>
.venue-detail {
  padding-bottom: 118px;
}

/* ================= 赛事海报级场馆头部舱 ================= */
.head {
  display: flex;
  gap: 22px;
  padding: 18px;
  margin-bottom: 16px;
  overflow: hidden;
}

.cover {
  position: relative;
  width: 316px;
  height: 196px;
  border-radius: var(--fv-radius);
  overflow: hidden;
  flex-shrink: 0;
}

.cover img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  z-index: 1;
}

.cover-emblem {
  position: absolute;
  inset: 0;
}

.cover-badges {
  position: absolute;
  left: 12px;
  top: 12px;
  z-index: 2;
  display: flex;
  align-items: center;
  gap: 6px;
}

.open-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 700;
  color: var(--fv-on-dark);
  background: color-mix(in srgb, var(--fv-green) 86%, transparent);
  backdrop-filter: blur(6px);
}

.open-badge.off {
  background: var(--fv-glass-dark);
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--fv-on-dark);
}

.sport-pill {
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 700;
  color: var(--fv-on-dark);
  background: var(--fv-glass-dark);
  border: 1px solid rgba(255, 255, 255, 0.2);
  backdrop-filter: blur(6px);
}

.info {
  flex: 1;
  min-width: 0;
}

.name {
  margin: 2px 0 8px;
  font-size: 24px;
  font-weight: 850;
  color: var(--fv-text);
  letter-spacing: -0.02em;
}

.score-line {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.score {
  color: var(--fv-gold);
  font-size: 13px;
  font-weight: 700;
}

.meta-row {
  display: flex;
  gap: 18px;
  flex-wrap: wrap;
}

.meta {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--fv-text-2);
  font-size: 13.5px;
}

.meta .mi {
  color: var(--fv-text-3);
  flex-shrink: 0;
}

.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.tag {
  font-size: 11.5px;
  padding: 2px 11px;
  border-radius: 999px;
  color: var(--fv-text-2);
  background: var(--fv-bg-soft);
  border: 1px solid var(--fv-border);
}

.intro {
  color: var(--fv-text-3);
  font-size: 13px;
  line-height: 1.75;
  margin: 12px 0 0;
}

.price-card {
  align-self: center;
  text-align: center;
  padding: 20px 26px;
  border-radius: var(--fv-radius);
  --fv-ring-fill: var(--fv-primary-tint);
  flex-shrink: 0;
}

.pc-label {
  font-size: 11.5px;
  color: var(--fv-text-3);
  letter-spacing: 0.08em;
}

.pc-val {
  color: var(--fv-primary);
  font-size: 32px;
  font-weight: 850;
  line-height: 1.2;
}

.pc-val span {
  font-size: 15px;
  margin-right: 1px;
}

.pc-unit {
  font-size: 11px;
  color: var(--fv-text-3);
}

@media (max-width: 860px) {
  .head {
    flex-direction: column;
  }
  .cover {
    width: 100%;
  }
  .price-card {
    align-self: stretch;
  }
}

/* ================= 日期与场地控制舱 ================= */
.booking {
  padding: 20px 22px 24px;
  margin-bottom: 16px;
}

.date-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.chips {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}

.chip {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 76px;
  padding: 8px 14px;
  border-radius: var(--fv-radius);
  border: 1.5px solid var(--fv-border);
  background: var(--fv-surface);
  font-family: inherit;
  cursor: pointer;
  transition: all var(--fv-trans-fast);
}

.chip .chip-name {
  font-size: 13.5px;
  font-weight: 700;
  color: var(--fv-text-2);
}

.chip .chip-meta {
  font-size: 11px;
  color: var(--fv-text-3);
}

.chip:hover {
  border-color: var(--fv-primary-tint-border);
}

.chip.on {
  border-color: var(--fv-primary);
  background: var(--fv-primary-tint);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--fv-primary) 14%, transparent);
}

.chip.on .chip-name {
  color: var(--fv-primary);
}

.more-date {
  width: 136px;
}

.date-tip {
  color: var(--fv-text-3);
  font-size: 12px;
  margin-left: auto;
}

.court-seg {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.court-tab {
  padding: 8px 18px;
  border-radius: 999px;
  border: 1.5px solid var(--fv-border);
  background: var(--fv-surface);
  color: var(--fv-text-2);
  font-family: inherit;
  font-size: 13.5px;
  font-weight: 650;
  cursor: pointer;
  transition: all var(--fv-trans-fast);
}

.court-tab em {
  font-style: normal;
  color: var(--fv-text-3);
  font-weight: 450;
  margin-left: 3px;
}

.court-tab:hover {
  border-color: var(--fv-primary-tint-border);
  color: var(--fv-text);
}

.court-tab.on {
  border-color: var(--fv-primary);
  color: var(--fv-primary);
  background: var(--fv-primary-tint);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--fv-primary) 12%, transparent);
}

.court-tab.on em {
  color: var(--fv-primary);
  opacity: 0.8;
}

.legend {
  display: flex;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 14px;
  font-size: 12px;
  color: var(--fv-text-3);
}

.legend span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.lg {
  width: 12px;
  height: 12px;
  border-radius: 4px;
  display: inline-block;
}

.lg-free {
  background: var(--fv-surface);
  border: 1.5px solid var(--fv-green);
}

.lg-sel {
  background: var(--fv-primary-grad);
}

.lg-lock {
  background: var(--fv-stripe-disabled);
  border: 1.5px dashed var(--fv-border-strong);
}

.lg-booked {
  background: var(--fv-red-tint);
  border: 1.5px solid var(--fv-red-border);
}

.lg-off {
  background: var(--fv-bg-soft);
  border: 1.5px solid var(--fv-border);
}

/* ================= 影院选座级时段矩阵 ================= */
.slots {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(134px, 1fr));
  gap: 11px;
  min-height: 96px;
}

.slot {
  position: relative;
  border-radius: 14px;
  padding: 12px 10px 10px;
  text-align: center;
  user-select: none;
  border: 1.5px solid var(--fv-border);
  transition: transform var(--fv-trans-fast), box-shadow var(--fv-trans-fast), border-color var(--fv-trans-fast), background var(--fv-trans-fast);
}

.slot .t {
  font-size: 14px;
  font-weight: 750;
  letter-spacing: -0.02em;
}

.slot .p {
  font-size: 13px;
  font-weight: 650;
  margin-top: 3px;
}

.slot .st {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  font-size: 11px;
  font-weight: 600;
  margin-top: 5px;
}

.st-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--fv-green);
}

/* 可约：清爽高对比卡片面 + 柔和绿边与绿点 */
.slot.s0 {
  background: var(--fv-surface);
  border-color: var(--fv-green-border);
  color: var(--fv-text);
  cursor: pointer;
}

.slot.s0 .p {
  color: var(--fv-primary);
}

.slot.s0 .st {
  color: var(--fv-green);
}

.slot.s0:hover {
  transform: translateY(-3px);
  border-color: var(--fv-green);
  background: var(--fv-green-tint);
  box-shadow: 0 8px 20px color-mix(in srgb, var(--fv-green) 20%, transparent);
}

.slot.s0:focus-visible {
  outline: 2px solid var(--fv-green);
  outline-offset: 2px;
}

/* 已选中：高对比品牌渐变 + 顶部内高光 + 深色对勾角标 */
.slot.selected {
  background: var(--fv-primary-grad);
  border-color: transparent;
  color: var(--fv-on-brand) !important;
  box-shadow: var(--fv-glass-highlight), var(--fv-shadow-primary);
  transform: translateY(-2px);
}

.slot.selected .p {
  color: var(--fv-on-dark);
}

.slot.selected .st {
  color: var(--fv-on-dark-muted);
}

.slot .check {
  position: absolute;
  top: -7px;
  right: -7px;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: var(--fv-ink);
  color: var(--fv-green-bright);
  display: flex;
  align-items: center;
  justify-content: center;
  border: 2px solid var(--fv-surface);
  box-shadow: var(--fv-shadow-sm);
}

/* 锁场支付中：克制斜纹退后 */
.slot.s1 {
  background: var(--fv-stripe-disabled), var(--fv-surface-2);
  border-style: dashed;
  border-color: var(--fv-border-strong);
  color: var(--fv-text-3);
  cursor: not-allowed;
}

.slot.s1 .t {
  text-decoration: line-through;
  text-decoration-color: color-mix(in srgb, var(--fv-text-3) 60%, transparent);
}

/* 已约满 */
.slot.s2 {
  background: var(--fv-stripe-disabled), var(--fv-red-tint);
  border-color: var(--fv-red-border);
  color: var(--fv-red);
  opacity: 0.78;
  cursor: not-allowed;
}

/* 不可用 */
.slot.s3 {
  background: var(--fv-stripe-disabled), var(--fv-bg-soft);
  color: var(--fv-text-3);
  cursor: not-allowed;
  opacity: 0.62;
}

.slot.sk {
  height: 78px;
}

.slot-empty {
  grid-column: 1 / -1;
  padding: 36px 0;
  text-align: center;
  color: var(--fv-text-3);
  font-size: 13px;
}

/* ================= 悬浮毛玻璃结算底栏 ================= */
.bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  border-top: 1px solid var(--fv-border);
  box-shadow: 0 -6px 24px rgba(15, 27, 45, 0.08), var(--fv-glass-highlight);
  z-index: 50;
}

.bar-inner {
  max-width: 1200px;
  margin: 0 auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 12px 16px;
  flex-wrap: wrap;
}

.selected-info {
  display: flex;
  align-items: baseline;
  gap: 10px;
  flex-wrap: wrap;
  font-size: 13.5px;
  color: var(--fv-text-2);
}

.sel-count b {
  color: var(--fv-primary);
  font-size: 16px;
}

.sel-hint {
  color: var(--fv-text-3);
}

.sel-desc {
  color: var(--fv-text-3);
  font-size: 12px;
  max-width: 280px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.total-wrap {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
}

.total-label {
  font-size: 12.5px;
  color: var(--fv-text-3);
}

.total {
  background: var(--fv-primary-grad);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
  font-size: 24px;
  font-weight: 850;
  letter-spacing: -0.03em;
}

.after {
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--fv-green-tint);
  border: 1px solid var(--fv-green-border);
  color: var(--fv-green);
  font-size: 11.5px;
  font-weight: 700;
}

.bar-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.coupon-select-wrap {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.coupon-ic {
  color: var(--fv-primary);
  flex-shrink: 0;
}

.coupon-select {
  width: 204px;
}

.bar-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  height: 42px;
  padding: 0 22px;
  border-radius: var(--fv-radius);
  font-family: inherit;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
  border: 1px solid var(--fv-border);
  background: var(--fv-surface);
  color: var(--fv-text-2);
  transition: transform var(--fv-trans-fast), box-shadow var(--fv-trans-fast), opacity var(--fv-trans-fast), border-color var(--fv-trans-fast);
}

.bar-btn.ghost:hover:not(:disabled) {
  color: var(--fv-primary);
  border-color: var(--fv-primary-tint-border);
}

.bar-btn.primary {
  border: none;
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  box-shadow: var(--fv-glass-highlight), var(--fv-shadow-primary);
}

.bar-btn.primary:hover:not(:disabled) {
  transform: translateY(-1px);
  filter: brightness(1.05);
}

.bar-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.form-tip {
  margin-left: 10px;
  color: var(--fv-text-3);
  font-size: 12px;
}

/* ================= 首屏加载骨架 ================= */
.sk-head {
  display: flex;
  gap: 22px;
  padding: 18px;
  margin-bottom: 16px;
}

.sk-cover {
  width: 316px;
  height: 196px;
  flex-shrink: 0;
}

.sk-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding-top: 10px;
}

.sk-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(134px, 1fr));
  gap: 11px;
}

.sk-slot {
  height: 78px;
}

/* ================= 用户评价 ================= */
.reviews {
  padding: 20px;
  margin-bottom: 16px;
}

.rv-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.rv-title {
  margin: 0;
  font-size: 17px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.rv-ic {
  color: var(--fv-primary);
}

.rv-count {
  font-size: 12px;
  padding: 2px 9px;
  border-radius: 999px;
  background: var(--fv-bg-soft);
  border: 1px solid var(--fv-border);
  color: var(--fv-text-2);
}

.rv-skel {
  min-height: 96px;
}

.rv-sk-item {
  padding: 12px 0;
  display: flex;
  flex-direction: column;
  gap: 9px;
  border-bottom: 1px dashed var(--fv-border);
}

.rv-sk-item:last-child {
  border-bottom: none;
}

.rv-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.rv-item {
  padding: 13px 0;
  border-bottom: 1px dashed var(--fv-border);
}

.rv-item:last-child {
  border-bottom: none;
}

.rv-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 6px;
  flex-wrap: wrap;
}

.rv-avatar {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: var(--fv-primary-tint);
  border: 1px solid var(--fv-primary-tint-border);
  color: var(--fv-primary);
  font-size: 11px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.rv-user {
  font-size: 13px;
  font-weight: 650;
  color: var(--fv-text);
}

.rv-time {
  margin-left: auto;
  font-size: 12px;
  color: var(--fv-text-3);
}

.rv-content {
  margin: 0;
  font-size: 13.5px;
  line-height: 1.7;
  color: var(--fv-text-2);
  white-space: pre-wrap;
  word-break: break-word;
}

.rv-page {
  display: flex;
  justify-content: center;
  padding-top: 10px;
}

@media (max-width: 640px) {
  .venue-detail {
    padding-bottom: 168px;
  }
  .booking {
    padding: 14px;
  }
  .slots {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .bar-actions {
    width: 100%;
  }
  .coupon-select-wrap {
    width: 100%;
  }
  .coupon-select {
    flex: 1;
    width: auto;
  }
  .bar-btn {
    flex: 1;
    padding: 0 14px;
  }
}
</style>
