<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Building2,
  Check,
  Clock,
  MessageSquare,
  Plus,
  RefreshCw,
  Target,
  Timer,
  UserCheck,
  Users
} from 'lucide-vue-next'
import { groupDetail, groupOngoing } from '../api/group'
import { joinGroup, resolveCreatedOrder } from '../api/order'
import PayDialog from '../components/PayDialog.vue'
import SkeletonGrid from '../components/SkeletonGrid.vue'
import EmptyState from '../components/EmptyState.vue'
import { useUserStore } from '../stores/user'
import {
  dateTimeShort,
  GROUP_MEMBER_STATUS_MAP,
  GROUP_STATUS_MAP
} from '../utils/format'
import { timeRangeText } from '../utils/view'

const router = useRouter()
const user = useUserStore()

/* ---------- 拼场大厅 ---------- */
const list = ref([])
const loading = ref(false)

async function loadList() {
  loading.value = true
  try {
    const data = await groupOngoing()
    list.value = Array.isArray(data) ? data : data?.list || []
  } catch {
    list.value = []
  } finally {
    loading.value = false
  }
}

function pct(g) {
  const joined = Number(g.joinedNum) || 0
  const need = Number(g.needNum) || 0
  if (!need) return 0
  return Math.min(100, Math.round((joined / need) * 100))
}

function remainNum(g) {
  return Math.max(0, (Number(g.needNum) || 0) - (Number(g.joinedNum) || 0))
}

/**
 * 可视化组队席位槽：根据 joinedNum/needNum 最多展开 6 席，超出折叠为 +N
 */
function seatPlan(g) {
  const need = Math.max(0, Number(g.needNum) || 0)
  const joined = Math.min(need, Math.max(0, Number(g.joinedNum) || 0))
  const MAX_VISIBLE = 6
  const visibleCount = Math.min(need, MAX_VISIBLE)
  const slots = []
  for (let i = 0; i < visibleCount; i++) {
    slots.push({ filled: i < joined, idx: i + 1 })
  }
  return {
    slots,
    overflow: Math.max(0, need - MAX_VISIBLE)
  }
}

function expired(g) {
  if (!g.expireAt) return false
  return new Date(String(g.expireAt).replace(' ', 'T')).getTime() < Date.now()
}

function joinDisabledReason(g) {
  if (remainNum(g) <= 0) return '已满员'
  if (expired(g)) return '已截止'
  return ''
}

function statusCls(s) {
  return { 0: 'st-open', 1: 'st-full' }[Number(s)] || 'st-gray'
}

/* ---------- 查看详情 ---------- */
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

async function openDetail(g) {
  detailVisible.value = true
  detailLoading.value = true
  try {
    detail.value = await groupDetail(g.groupNo ?? g.id)
  } catch {
    detail.value = null
  } finally {
    detailLoading.value = false
  }
}

/* ---------- 加入拼场 ---------- */
const joiningNo = ref('')
const payVisible = ref(false)
const payOrderNo = ref('')
const payAmount = ref(null)

async function join(g) {
  if (!user.isLogin) {
    ElMessageBox.confirm('登录后才能加入拼场，是否前往登录？', '提示', { type: 'warning' })
      .then(() => router.push({ path: '/login', query: { redirect: '/groups' } }))
      .catch(() => {})
    return
  }
  if (joiningNo.value) return
  joiningNo.value = String(g.groupNo ?? g.id)
  try {
    await ElMessageBox.confirm(
      `确定加入「${g.title || '该拼场'}」吗？加入后需在 15 分钟内完成支付。`,
      '加入拼场',
      { type: 'info', confirmButtonText: '确定加入', cancelButtonText: '再看看' }
    )
  } catch {
    joiningNo.value = ''
    return
  }
  try {
    const created = await joinGroup(g.groupNo ?? g.id)
    const { orderNo, payAmountCents } = await resolveCreatedOrder(created)
    if (!orderNo) {
      ElMessage.error('下单返回异常，请稍后重试')
      return
    }
    payOrderNo.value = orderNo
    payAmount.value = payAmountCents
    payVisible.value = true
  } catch {
    /* 错误已统一提示 */
  } finally {
    joiningNo.value = ''
  }
}

function onPaySuccess() {
  ElMessage.success('支付成功，等待成团')
  loadList()
}

function onPayCancel() {
  ElMessage.info('已暂不支付，可在「我的订单」中继续支付，超时未支付名额自动释放')
  loadList()
}

onMounted(loadList)
</script>

<template>
  <div class="groups">
    <header class="page-head">
      <span class="head-icon" aria-hidden="true">
        <Users :size="22" :stroke-width="1.9" />
      </span>
      <div class="head-titles">
        <h2>拼场大厅</h2>
        <p class="head-sub">找到同频球友 —— 人齐自动成团，截止未满自动全额退款</p>
      </div>
      <button type="button" class="ghost-btn refresh" @click="loadList">
        <RefreshCw :size="14" :stroke-width="1.9" aria-hidden="true" />
        刷新大厅
      </button>
    </header>

    <SkeletonGrid v-if="loading" :count="6" />
    <template v-else>
      <div v-if="list.length" class="group-grid">
        <article
          v-for="(g, i) in list"
          :key="g.groupNo ?? g.id"
          v-reveal="(i % 4) * 60"
          class="g-card fv-card"
        >
          <div class="g-top">
            <div class="g-title" :title="g.title">{{ g.title || '拼场邀约' }}</div>
            <span class="st-chip" :class="statusCls(g.status)">
              <i class="st-dot" aria-hidden="true"></i>
              {{ GROUP_STATUS_MAP[g.status] || '拼场' }}
            </span>
          </div>

          <div class="g-meta">
            <Building2 :size="13" :stroke-width="1.9" class="mi" aria-hidden="true" />
            <span>{{ g.venueName || '-' }}</span>
          </div>
          <div class="g-meta fv-mono">
            <Clock :size="13" :stroke-width="1.9" class="mi" aria-hidden="true" />
            <span>{{ timeRangeText(g) }}</span>
          </div>
          <div v-if="g.note" class="g-note" :title="g.note">
            <MessageSquare :size="12" :stroke-width="1.9" class="mi" aria-hidden="true" />
            <span>{{ g.note }}</span>
          </div>

          <!-- 可视化组队席位槽 -->
          <div class="seat-box">
            <div class="seat-row" :aria-label="`已加入 ${g.joinedNum ?? 0} 人，共需 ${g.needNum ?? 0} 人`">
              <span
                v-for="slot in seatPlan(g).slots"
                :key="slot.idx"
                class="seat-circle"
                :class="slot.filled ? 'is-filled' : 'is-open'"
                :title="slot.filled ? `已就位 #${slot.idx}` : '空缺席位，待加入'"
              >
                <UserCheck v-if="slot.filled" :size="13" :stroke-width="2.1" aria-hidden="true" />
                <Plus v-else :size="13" :stroke-width="2.1" aria-hidden="true" />
              </span>
              <span v-if="seatPlan(g).overflow > 0" class="seat-more fv-mono">
                +{{ seatPlan(g).overflow }}
              </span>
              <span v-if="remainNum(g) > 0" class="seat-cta-pill fv-mono">
                {{ g.needNum }} 缺 {{ remainNum(g) }}
              </span>
              <span v-else class="seat-cta-pill is-done">
                <Check :size="11" :stroke-width="2.6" aria-hidden="true" />
                已满员
              </span>
            </div>

            <div class="prog-track">
              <div class="prog-fill" :style="{ width: pct(g) + '%' }"></div>
            </div>
            <div class="prog-row">
              <span class="prog-num fv-mono">
                <b>{{ g.joinedNum ?? 0 }}</b> / {{ g.needNum ?? '-' }} 席位
              </span>
              <span class="prog-hint">{{ remainNum(g) > 0 ? 'AA 均摊 · 加入即锁位' : '成团就绪' }}</span>
            </div>
          </div>

          <div class="g-foot">
            <span class="expire fv-mono" title="报名截止时间">
              <Timer :size="12" :stroke-width="1.9" aria-hidden="true" />
              截止 {{ dateTimeShort(g.expireAt) || '-' }}
            </span>
            <span class="init-time fv-mono">{{ dateTimeShort(g.createdAt) || '-' }}</span>
          </div>

          <div class="g-actions">
            <button type="button" class="btn ghost" @click="openDetail(g)">查看详情</button>
            <button
              type="button"
              class="btn primary"
              :disabled="joiningNo === String(g.groupNo ?? g.id) || !!joinDisabledReason(g)"
              :title="joinDisabledReason(g)"
              @click="join(g)"
            >
              <Users v-if="!joinDisabledReason(g)" :size="14" :stroke-width="2" aria-hidden="true" />
              {{ joiningNo === String(g.groupNo ?? g.id) ? '加入中…' : joinDisabledReason(g) || '加入拼场' }}
            </button>
          </div>
        </article>
      </div>
      <EmptyState v-else icon="users" title="暂无招募中的拼场" description="可以去场馆详情页发起一场新拼场">
        <button type="button" class="btn primary" @click="router.push('/')">去逛场馆</button>
      </EmptyState>
    </template>

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailVisible" title="拼场详情" width="min(560px, 92vw)">
      <div class="detail-body">
        <div v-if="detailLoading" class="d-skel">
          <div class="sk-line fv-skeleton w50"></div>
          <div class="sk-line fv-skeleton w90"></div>
          <div class="sk-line fv-skeleton w70"></div>
          <div class="sk-line fv-skeleton w40"></div>
        </div>

        <template v-else-if="detail">
          <div class="d-head">
            <div class="d-title">{{ detail.title || '-' }}</div>
            <span class="st-chip" :class="statusCls(detail.status)">
              <i class="st-dot" aria-hidden="true"></i>
              {{ GROUP_STATUS_MAP[detail.status] || '-' }}
            </span>
          </div>

          <div class="d-grid">
            <div class="d-item">
              <span class="k">
                <Building2 :size="12" :stroke-width="1.9" aria-hidden="true" />
                场馆
              </span>
              <span class="v">{{ detail.venueName || '-' }}</span>
            </div>
            <div class="d-item">
              <span class="k">
                <Clock :size="12" :stroke-width="1.9" aria-hidden="true" />
                场次时间
              </span>
              <span class="v fv-mono">{{ timeRangeText(detail) }}</span>
            </div>
            <div class="d-item">
              <span class="k">
                <UserCheck :size="12" :stroke-width="1.9" aria-hidden="true" />
                已加入
              </span>
              <span class="v fv-mono">{{ detail.joinedNum ?? 0 }} 人</span>
            </div>
            <div class="d-item">
              <span class="k">
                <Target :size="12" :stroke-width="1.9" aria-hidden="true" />
                成团人数
              </span>
              <span class="v fv-mono">{{ detail.needNum ?? '-' }} 人</span>
            </div>
            <div class="d-item wide">
              <span class="k">
                <MessageSquare :size="12" :stroke-width="1.9" aria-hidden="true" />
                招募说明
              </span>
              <span class="v">{{ detail.note || '无' }}</span>
            </div>
            <div class="d-item wide">
              <span class="k">
                <Timer :size="12" :stroke-width="1.9" aria-hidden="true" />
                截止时间
              </span>
              <span class="v fv-mono">{{ dateTimeShort(detail.expireAt) || '-' }}</span>
            </div>
          </div>

          <div class="members-title">已报名球友</div>
          <div v-if="(detail.members || []).length" class="member-list">
            <div v-for="(m, idx) in detail.members" :key="idx" class="member-row">
              <span class="m-avatar">{{ (m.nickname || '客')[0] }}</span>
              <span class="m-name">{{ m.nickname || '-' }}</span>
              <span class="m-st" :class="Number(m.status) === 1 ? 'ok' : 'ref'">
                {{ GROUP_MEMBER_STATUS_MAP[m.status] || m.status }}
              </span>
              <span class="m-time fv-mono">{{ dateTimeShort(m.joinedAt) || '-' }}</span>
            </div>
          </div>
          <EmptyState v-else icon="users" title="还没有成员加入" />
        </template>

        <EmptyState v-else icon="users" title="拼场不存在或已结束" />
      </div>
    </el-dialog>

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
.refresh {
  margin-left: auto;
}

.group-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(294px, 1fr));
  gap: 16px;
}

.g-card {
  padding: 18px 18px 16px;
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.g-card:hover {
  transform: translateY(-4px);
  box-shadow: var(--fv-shadow-md);
  border-color: var(--fv-primary-tint-border);
}

.g-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.g-title {
  font-size: 15.5px;
  font-weight: 750;
  color: var(--fv-text);
  line-height: 1.4;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.g-meta {
  font-size: 12.5px;
  color: var(--fv-text-2);
  display: flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.g-meta .mi,
.g-note .mi {
  color: var(--fv-text-3);
  flex-shrink: 0;
}

.g-note {
  font-size: 12px;
  color: var(--fv-text-3);
  display: flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.st-chip {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 2px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 700;
  white-space: nowrap;
}

.st-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.st-chip.st-open {
  color: var(--fv-primary);
  background: var(--fv-primary-tint);
  border: 1px solid var(--fv-primary-tint-border);
}

.st-chip.st-full {
  color: var(--fv-green);
  background: var(--fv-green-tint);
  border: 1px solid var(--fv-green-border);
}

.st-chip.st-gray {
  color: var(--fv-text-3);
  background: var(--fv-bg-soft);
  border: 1px solid var(--fv-border);
}

/* 可视化竞技席位槽 */
.seat-box {
  margin-top: 4px;
  padding: 11px 12px;
  border-radius: var(--fv-radius);
  background: var(--fv-surface-2);
  border: 1px solid var(--fv-border);
}

.seat-row {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}

.seat-circle {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.seat-circle.is-filled {
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  box-shadow: var(--fv-shadow-primary-sm);
}

.seat-circle.is-open {
  border: 1.5px dashed var(--fv-primary);
  background: var(--fv-primary-tint);
  color: var(--fv-primary);
  animation: seat-breathe 2.2s ease-in-out infinite;
}

@keyframes seat-breathe {
  0%, 100% { opacity: 1; transform: scale(1); }
  50% { opacity: 0.62; transform: scale(0.95); }
}

.seat-more {
  height: 28px;
  padding: 0 8px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 700;
  color: var(--fv-text-2);
  background: var(--fv-bg-soft);
  border: 1px solid var(--fv-border);
  display: inline-flex;
  align-items: center;
}

.seat-cta-pill {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 9px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 750;
  color: var(--fv-primary);
  background: var(--fv-primary-tint);
  border: 1px solid var(--fv-primary-tint-border);
}

.seat-cta-pill.is-done {
  color: var(--fv-green);
  background: var(--fv-green-tint);
  border-color: var(--fv-green-border);
}

.prog-track {
  height: 6px;
  border-radius: 999px;
  background: var(--fv-bg-soft);
  overflow: hidden;
}

.prog-fill {
  height: 100%;
  border-radius: 999px;
  background: var(--fv-primary-grad);
  transition: width var(--fv-trans);
}

.prog-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  margin-top: 6px;
}

.prog-num {
  font-size: 12px;
  color: var(--fv-text-2);
}

.prog-num b {
  font-size: 15px;
  font-weight: 800;
  color: var(--fv-text);
}

.prog-hint {
  font-size: 11.5px;
  color: var(--fv-text-3);
}

.g-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
  padding-top: 8px;
  border-top: 1px dashed var(--fv-border);
  font-size: 11.5px;
  color: var(--fv-text-3);
}

.expire {
  color: var(--fv-text-2);
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.g-actions {
  margin-top: auto;
  display: flex;
  gap: 10px;
}

.g-actions .btn {
  flex: 1;
}

/* 详情弹窗 */
.detail-body {
  min-height: 120px;
}

.d-skel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 6px 0;
}

.d-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.d-title {
  font-size: 17px;
  font-weight: 800;
  color: var(--fv-text);
  line-height: 1.4;
}

.d-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.d-item {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 9px 12px;
  border-radius: var(--fv-radius-sm);
  background: var(--fv-surface-2);
  border: 1px solid var(--fv-border);
}

.d-item.wide {
  grid-column: 1 / -1;
}

.d-item .k {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11px;
  color: var(--fv-text-3);
}

.d-item .v {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--fv-text);
  word-break: break-all;
}

.members-title {
  margin: 16px 0 8px;
  font-size: 13.5px;
  font-weight: 700;
  color: var(--fv-text);
  display: flex;
  align-items: center;
  gap: 8px;
}

.members-title::before {
  content: '';
  width: 4px;
  height: 14px;
  border-radius: 2px;
  background: var(--fv-primary-grad);
}

.member-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.member-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  border-radius: var(--fv-radius-sm);
  background: var(--fv-surface-2);
  border: 1px solid var(--fv-border);
}

.m-avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  font-size: 13px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.m-name {
  flex: 1;
  min-width: 0;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--fv-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.m-st {
  font-size: 11px;
  font-weight: 700;
  padding: 1px 9px;
  border-radius: 999px;
  white-space: nowrap;
}

.m-st.ok {
  color: var(--fv-green);
  background: var(--fv-green-tint);
  border: 1px solid var(--fv-green-border);
}

.m-st.ref {
  color: var(--fv-text-3);
  background: var(--fv-bg-soft);
  border: 1px solid var(--fv-border);
}

.m-time {
  font-size: 11.5px;
  color: var(--fv-text-3);
  white-space: nowrap;
}

@media (max-width: 520px) {
  .m-time {
    display: none;
  }
  .d-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .group-grid {
    grid-template-columns: 1fr;
  }
  .refresh {
    margin-left: 0;
  }
}
</style>
