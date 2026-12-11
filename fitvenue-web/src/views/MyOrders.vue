<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Building2,
  Calendar,
  Check,
  Copy,
  PencilLine,
  QrCode,
  ReceiptText,
  RefreshCw,
  Timer
} from 'lucide-vue-next'
import { cancelOrder, getCheckinCode, myOrders } from '../api/order'
import { addReview } from '../api/venue'
import PayDialog from '../components/PayDialog.vue'
import EmptyState from '../components/EmptyState.vue'
import {
  centsToYuan,
  dateTimeShort,
  orderStatusText,
  orderTypeText
} from '../utils/format'
import { timeRangeText } from '../utils/view'

/* ---------- 订单列表 ---------- */
const list = ref([])
const total = ref(0)
const loading = ref(false)
const page = reactive({ current: 1, size: 10 })

async function loadList() {
  loading.value = true
  try {
    const data = await myOrders({ current: page.current, size: page.size })
    list.value = data?.list || []
    total.value = Number(data?.total) || 0
  } catch {
    list.value = []
  } finally {
    loading.value = false
  }
}

function onPageChange(current) {
  page.current = current
  loadList()
}

function statusCls(s) {
  return { 1: 'st-pay', 2: 'st-paid', 3: 'st-done', 4: 'st-cancel', 5: 'st-refund' }[Number(s)] || 'st-cancel'
}

function typeCls(t) {
  return Number(t) === 2 ? 't-group' : 't-direct'
}

/* ---------- 模拟支付 ---------- */
const payVisible = ref(false)
const payOrderNo = ref('')
const payAmount = ref(null)

function openPay(row) {
  payOrderNo.value = String(row.orderNo)
  payAmount.value = row.payAmountCents ?? row.totalAmountCents ?? null
  payVisible.value = true
}

function onPaySuccess() {
  ElMessage.success('支付成功')
  loadList()
}

function onPayCancel() {
  ElMessage.info('已暂不支付，订单保留，15 分钟内可回来继续支付')
  loadList()
}

/* ---------- 取消订单 ---------- */
async function onCancel(row) {
  try {
    await ElMessageBox.confirm(
      `确定取消订单 ${row.orderNo} 吗？取消后时段将立即释放。`,
      '取消订单',
      { type: 'warning', confirmButtonText: '确定取消', cancelButtonText: '再想想' }
    )
  } catch {
    return
  }
  try {
    await cancelOrder(row.orderNo)
    ElMessage.success('订单已取消')
    loadList()
  } catch {
    /* 错误已统一提示 */
  }
}

/* ---------- 核销码 ---------- */
const codeVisible = ref(false)
const codeValue = ref('')
const codeCopied = ref(false)

async function showCheckinCode(row) {
  try {
    const data = await getCheckinCode(row.orderNo)
    codeValue.value = typeof data === 'string' ? data : data?.code || ''
    codeCopied.value = false
    codeVisible.value = true
  } catch {
    /* 错误已统一提示 */
  }
}

async function copyCode() {
  if (!codeValue.value) return
  try {
    await navigator.clipboard.writeText(codeValue.value)
    codeCopied.value = true
    ElMessage.success('核销码已复制')
    setTimeout(() => {
      codeCopied.value = false
    }, 1800)
  } catch {
    ElMessage.info('请直接向管理员出示下方 6 位数字')
  }
}

/* ---------- 评价 ---------- */
const reviewVisible = ref(false)
const reviewSubmitting = ref(false)
const reviewTarget = ref(null)
const reviewForm = reactive({ score: 5, content: '' })
const reviewedNos = ref(new Set())

function openReview(row) {
  reviewTarget.value = row
  reviewForm.score = 5
  reviewForm.content = ''
  reviewVisible.value = true
}

async function submitReview() {
  if (!reviewForm.score) {
    ElMessage.warning('请先打分')
    return
  }
  if (!reviewForm.content.trim()) {
    ElMessage.warning('请填写评价内容')
    return
  }
  reviewSubmitting.value = true
  try {
    await addReview({
      venueId: reviewTarget.value.venueId,
      orderNo: reviewTarget.value.orderNo,
      score: reviewForm.score,
      content: reviewForm.content.trim()
    })
    reviewedNos.value = new Set(reviewedNos.value).add(String(reviewTarget.value.orderNo))
    ElMessage.success('评价成功，感谢你的反馈')
    reviewVisible.value = false
  } catch {
    /* 错误已统一提示 */
  } finally {
    reviewSubmitting.value = false
  }
}

onMounted(loadList)
</script>

<template>
  <div class="my-orders">
    <header class="page-head">
      <span class="head-icon" aria-hidden="true">
        <ReceiptText :size="22" :stroke-width="1.9" />
      </span>
      <div class="head-titles">
        <h2>我的订单</h2>
        <p class="head-sub">电子入场凭证 —— 待支付订单 15 分钟内未支付将自动取消并释放时段</p>
      </div>
      <button type="button" class="ghost-btn refresh" @click="loadList">
        <RefreshCw :size="14" :stroke-width="1.9" aria-hidden="true" />
        刷新订单
      </button>
    </header>

    <div v-if="loading" class="sk-list">
      <div v-for="i in page.size" :key="i" class="sk-row fv-card">
        <div class="sk-main">
          <div class="sk-line fv-skeleton w40"></div>
          <div class="sk-line fv-skeleton w70"></div>
          <div class="sk-line fv-skeleton w55"></div>
        </div>
        <div class="sk-side fv-skeleton"></div>
      </div>
    </div>

    <template v-else>
      <div v-if="list.length" class="order-list">
        <article
          v-for="(row, i) in list"
          :key="row.orderNo"
          v-reveal="(i % 3) * 50"
          class="order-pass fv-card"
          :class="statusCls(row.status)"
        >
          <div class="o-main">
            <div class="o-title-row">
              <span class="o-venue">
                <Building2 :size="15" :stroke-width="1.9" class="oi" aria-hidden="true" />
                {{ row.venueName || '-' }}
              </span>
              <span class="type-chip" :class="typeCls(row.type)">{{ orderTypeText(row.type) }}</span>
              <span class="st-chip" :class="statusCls(row.status)">
                <i class="st-dot" aria-hidden="true"></i>
                {{ orderStatusText(row.status) }}
              </span>
            </div>

            <div class="o-time fv-mono">
              <Calendar :size="14" :stroke-width="1.9" class="oi" aria-hidden="true" />
              {{ timeRangeText(row) }}
            </div>

            <div class="o-meta">
              <span class="o-no fv-mono" :title="row.orderNo">NO. {{ row.orderNo }}</span>
              <span class="o-dot">·</span>
              <span class="fv-mono">下单 {{ dateTimeShort(row.createdAt) || '-' }}</span>
            </div>

            <div v-if="Number(row.status) === 1" class="o-hint">
              <Timer :size="13" :stroke-width="2" aria-hidden="true" />
              15 分钟内未支付将自动取消并释放所选时段
            </div>
          </div>

          <div class="pass-stub">
            <div class="o-amount">
              <span class="amt-label">实付</span>
              <span class="cur">¥</span>
              <span class="val fv-mono fv-grad-text">{{ centsToYuan(row.payAmountCents ?? row.totalAmountCents) }}</span>
            </div>

            <div class="o-actions">
              <template v-if="Number(row.status) === 1">
                <button type="button" class="btn primary" @click="openPay(row)">立即支付</button>
                <button type="button" class="btn ghost" @click="onCancel(row)">取消</button>
              </template>
              <button v-else-if="Number(row.status) === 2" type="button" class="btn primary stub-cta" @click="showCheckinCode(row)">
                <QrCode :size="14" :stroke-width="2" aria-hidden="true" />
                出示核销码
              </button>
              <button
                v-else-if="Number(row.status) === 3 && !reviewedNos.has(String(row.orderNo))"
                type="button"
                class="btn ghost"
                @click="openReview(row)"
              >
                <PencilLine :size="14" :stroke-width="1.9" aria-hidden="true" />
                写评价
              </button>
              <span v-else class="no-op">已归档</span>
            </div>
          </div>
        </article>
      </div>
      <EmptyState v-else icon="receipt" title="暂无订单记录" description="去首页挑选心仪场馆约一场球吧" />
    </template>

    <div v-if="total > page.size" class="pager">
      <el-pagination
        background
        layout="prev, pager, next, total"
        :total="total"
        :page-size="page.size"
        :current-page="page.current"
        @current-change="onPageChange"
      />
    </div>

    <PayDialog
      v-model="payVisible"
      :order-no="payOrderNo"
      :amount-cents="payAmount"
      @success="onPaySuccess"
      @cancel="onPayCancel"
    />

    <!-- 票根核销码弹窗 -->
    <el-dialog v-model="codeVisible" title="电子入场核销码" width="min(420px, 92vw)" align-center>
      <div class="code-box">
        <div class="code-label">
          <QrCode :size="14" :stroke-width="1.9" aria-hidden="true" />
          请向场馆管理员出示以下 6 位核销码
        </div>
        <div class="code-stub court-lines fv-noise">
          <div class="code fv-mono">{{ codeValue || '· · · · · ·' }}</div>
        </div>
        <div class="code-actions">
          <button type="button" class="ghost-btn" @click="copyCode">
            <Check v-if="codeCopied" :size="14" :stroke-width="2.2" aria-hidden="true" />
            <Copy v-else :size="14" :stroke-width="1.9" aria-hidden="true" />
            {{ codeCopied ? '已复制' : '复制核销码' }}
          </button>
        </div>
        <div class="code-tip">
          核销通过后订单将自动转为「已完成」并增加信用分（核销码 5 分钟内有效）
        </div>
      </div>
    </el-dialog>

    <!-- 评价弹窗 -->
    <el-dialog v-model="reviewVisible" title="评价本次运动体验" width="min(460px, 92vw)">
      <div v-if="reviewTarget" class="review-target">
        <span class="rt-label">订单</span>
        <span class="rt-no fv-mono">{{ reviewTarget.orderNo }}</span>
        <span class="rt-venue">{{ reviewTarget.venueName || '' }}</span>
      </div>
      <el-form label-width="56px">
        <el-form-item label="评分">
          <el-rate v-model="reviewForm.score" allow-half show-score />
        </el-form-item>
        <el-form-item label="内容">
          <el-input
            v-model="reviewForm.content"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            placeholder="场地灯光、地板与服务怎么样？分享给其他球友吧"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="primary" :loading="reviewSubmitting" @click="submitReview">提交评价</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.refresh {
  margin-left: auto;
}

.sk-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.sk-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 18px;
}

.sk-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.sk-side {
  width: 130px;
  height: 44px;
  border-radius: var(--fv-radius-sm);
  flex-shrink: 0;
}

/* 电子入场凭证卡片 */
.order-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.order-pass {
  display: flex;
  align-items: stretch;
  overflow: hidden;
  border-left: 4px solid var(--fv-border-strong);
}

.order-pass.st-pay { border-left-color: var(--fv-primary); }
.order-pass.st-paid { border-left-color: var(--fv-gold); }
.order-pass.st-done { border-left-color: var(--fv-green); }
.order-pass.st-refund { border-left-color: var(--fv-red); }

.order-pass:hover {
  transform: translateY(-2px);
  box-shadow: var(--fv-shadow-md);
  border-color: var(--fv-primary-tint-border);
}

.o-main {
  flex: 1;
  min-width: 240px;
  padding: 16px 20px;
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.o-title-row {
  display: flex;
  align-items: center;
  gap: 9px;
  flex-wrap: wrap;
}

.o-venue {
  font-size: 16px;
  font-weight: 750;
  color: var(--fv-text);
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.o-venue .oi,
.o-time .oi {
  color: var(--fv-text-3);
  flex-shrink: 0;
}

.o-time {
  font-size: 13.5px;
  color: var(--fv-text-2);
  font-weight: 650;
  display: flex;
  align-items: center;
  gap: 6px;
}

.o-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--fv-text-3);
  flex-wrap: wrap;
}

.o-no {
  max-width: 260px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.o-hint {
  font-size: 12px;
  color: var(--fv-primary);
  background: var(--fv-primary-tint);
  border: 1px dashed var(--fv-primary-tint-border);
  border-radius: var(--fv-radius-sm);
  padding: 4px 10px;
  width: fit-content;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.type-chip {
  padding: 1px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
}

.type-chip.t-direct {
  color: var(--fv-text-2);
  background: var(--fv-bg-soft);
  border: 1px solid var(--fv-border);
}

.type-chip.t-group {
  color: var(--fv-primary);
  background: var(--fv-primary-tint);
  border: 1px solid var(--fv-primary-tint-border);
}

.st-chip {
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

.st-pay {
  color: var(--fv-primary);
  background: var(--fv-primary-tint);
  border: 1px solid var(--fv-primary-tint-border);
}

.st-paid {
  color: var(--fv-gold);
  background: var(--fv-gold-tint);
  border: 1px solid var(--fv-gold-border);
}

.st-done {
  color: var(--fv-green);
  background: var(--fv-green-tint);
  border: 1px solid var(--fv-green-border);
}

.st-cancel {
  color: var(--fv-text-3);
  background: var(--fv-bg-soft);
  border: 1px solid var(--fv-border);
}

.st-refund {
  color: var(--fv-red);
  background: var(--fv-red-tint);
  border: 1px solid var(--fv-red-border);
}

/* 票根副券区 */
.pass-stub {
  min-width: 224px;
  padding: 16px 20px;
  border-left: 1.5px dashed var(--fv-border-strong);
  background: var(--fv-surface-2);
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  justify-content: center;
  gap: 10px;
}

.o-amount {
  display: flex;
  align-items: baseline;
  gap: 3px;
}

.amt-label {
  font-size: 11.5px;
  color: var(--fv-text-3);
  margin-right: 3px;
}

.o-amount .cur {
  font-size: 13px;
  font-weight: 800;
  color: var(--fv-primary);
}

.o-amount .val {
  font-size: 26px;
  font-weight: 850;
  letter-spacing: -0.03em;
  line-height: 1.1;
}

.o-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.no-op {
  color: var(--fv-text-3);
  font-size: 12px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 20px;
}

/* 核销码票根 */
.code-box {
  text-align: center;
  padding: 4px 0;
}

.code-label {
  font-size: 12.5px;
  color: var(--fv-text-2);
  margin-bottom: 12px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.code-stub {
  background: var(--fv-member-pass-grad);
  border-radius: var(--fv-radius-lg);
  border: 1px solid var(--fv-gold-border);
  padding: 20px 12px;
  box-shadow: var(--fv-shadow-md);
}

.code {
  font-size: 40px;
  font-weight: 850;
  letter-spacing: 12px;
  text-indent: 12px;
  color: var(--fv-on-dark);
}

.code-actions {
  margin-top: 12px;
  display: flex;
  justify-content: center;
}

.code-tip {
  margin-top: 10px;
  color: var(--fv-text-3);
  font-size: 12px;
  line-height: 1.65;
  padding: 0 8px;
}

/* 评价弹窗 */
.review-target {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 13px;
  color: var(--fv-text-2);
  background: var(--fv-surface-2);
  border: 1px solid var(--fv-border);
  border-radius: var(--fv-radius-sm);
  padding: 9px 12px;
  margin-bottom: 14px;
}

.rt-label {
  color: var(--fv-text-3);
  font-size: 12px;
}

.rt-no {
  color: var(--fv-text);
}

.rt-venue {
  font-weight: 700;
  color: var(--fv-text);
}

@media (max-width: 680px) {
  .order-pass {
    flex-direction: column;
  }

  .pass-stub {
    border-left: none;
    border-top: 1.5px dashed var(--fv-border-strong);
    flex-direction: row;
    align-items: center;
    justify-content: space-between;
  }

  .refresh {
    margin-left: 0;
  }

  .code {
    font-size: 32px;
    letter-spacing: 8px;
    text-indent: 8px;
  }
}
</style>
