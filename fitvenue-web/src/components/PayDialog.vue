<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ShieldCheck } from 'lucide-vue-next'
import { payOrder } from '../api/order'
import { useCountUp } from '../composables/useCountUp'

const props = defineProps({
  modelValue: Boolean,
  orderNo: { type: String, default: '' },
  amountCents: { type: [Number, String], default: null },
  timeoutMs: { type: [Number, String], default: null }
})
const emit = defineEmits(['update:modelValue', 'success', 'cancel'])

const paying = ref(false)
const paid = ref(false)

/* ---------- 金额滚动 ---------- */
const amountYuan = computed(() => (props.amountCents == null ? 0 : Number(props.amountCents) / 100))
const amountDisplay = useCountUp(amountYuan, { duration: 700 })

/* ---------- 倒计时圆环 ---------- */
const totalSec = computed(() => Math.floor((Number(props.timeoutMs) || 15 * 60_000) / 1000))
const remainSec = ref(totalSec.value)
const R = 52
const CIRC = 2 * Math.PI * R
let timer = null

function startTimer() {
  stopTimer()
  remainSec.value = totalSec.value
  timer = setInterval(() => {
    remainSec.value = Math.max(remainSec.value - 1, 0)
    if (remainSec.value <= 0) stopTimer()
  }, 1000)
}

function stopTimer() {
  if (timer) clearInterval(timer)
  timer = null
}

const ringOffset = computed(() => CIRC * (1 - remainSec.value / totalSec.value))
const timeText = computed(() => {
  const m = Math.floor(remainSec.value / 60)
  const s = remainSec.value % 60
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
})
const urgent = computed(() => remainSec.value <= 120)

watch(
  () => props.modelValue,
  (v) => {
    if (v) {
      paid.value = false
      startTimer()
    } else {
      stopTimer()
    }
  }
)
onBeforeUnmount(stopTimer)

async function doPay() {
  if (!props.orderNo) return
  paying.value = true
  try {
    await payOrder(props.orderNo)
    paid.value = true
    stopTimer()
    emit('success')
    emit('update:modelValue', false)
  } catch {
    /* 失败提示由 request 拦截器统一处理 */
  } finally {
    paying.value = false
  }
}

function onClose() {
  if (!paid.value) emit('cancel')
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    width="min(400px, 92vw)"
    align-center
    :show-close="false"
    @update:model-value="(v) => emit('update:modelValue', v)"
    @closed="onClose"
  >
    <div class="receipt">
      <div class="receipt-head court-lines fv-noise">
        <div class="brand">
          <ShieldCheck :size="16" :stroke-width="2" aria-hidden="true" />
          FitVenue 收银台
        </div>
        <div class="sub fv-mono">MOCK PAYMENT · 模拟支付</div>
      </div>

      <div class="receipt-body">
        <div class="amount-block">
          <div class="amount-label">应付金额</div>
          <div class="amount">
            <span class="cur">¥</span>
            <span class="val fv-mono">{{ amountDisplay.toFixed(2) }}</span>
          </div>
        </div>

        <div class="ring-row">
          <div class="ring" :class="{ urgent }">
            <svg viewBox="0 0 120 120" aria-hidden="true">
              <circle class="ring-bg" cx="60" cy="60" :r="R" />
              <circle
                class="ring-fg"
                cx="60"
                cy="60"
                :r="R"
                :stroke-dasharray="CIRC"
                :stroke-dashoffset="ringOffset"
              />
            </svg>
            <div class="ring-text">
              <div class="time fv-mono">{{ timeText }}</div>
              <div class="ring-label">内完成支付</div>
            </div>
          </div>
          <div class="ring-tip">超时未支付，订单将<b>自动取消</b>并释放所选时段<br />（RocketMQ 延迟消息驱动）</div>
        </div>

        <div class="kv">
          <span class="k">订单号</span>
          <span class="v fv-mono">{{ orderNo || '-' }}</span>
        </div>
        <div class="kv">
          <span class="k">支付方式</span>
          <span class="v">模拟支付（演示环境）</span>
        </div>
      </div>

      <div class="receipt-foot">
        <button type="button" class="btn ghost" @click="emit('update:modelValue', false)">稍后支付</button>
        <button type="button" class="btn primary" :disabled="paying" @click="doPay">
          {{ paying ? '支付中…' : '模拟支付成功' }}
        </button>
      </div>
    </div>
  </el-dialog>
</template>

<style scoped>
.receipt {
  border-radius: var(--fv-radius-lg);
  overflow: hidden;
  margin: -10px;
}

.receipt-head {
  background: linear-gradient(135deg, var(--fv-ink-2), var(--fv-ink));
  color: var(--fv-on-dark);
  padding: 18px 22px 16px;
  text-align: center;
}
.receipt-head .brand {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 16px;
  font-weight: 800;
  letter-spacing: 0.04em;
}
.receipt-head .sub {
  margin-top: 3px;
  font-size: 10px;
  letter-spacing: 0.22em;
  color: var(--fv-on-dark-soft);
}

.receipt-body {
  padding: 18px 22px 6px;
  border-left: 1px solid var(--fv-border);
  border-right: 1px solid var(--fv-border);
  background: var(--fv-surface);
}
.amount-block {
  text-align: center;
  margin-bottom: 14px;
}
.amount-label {
  font-size: 12px;
  color: var(--fv-text-3);
  letter-spacing: 0.14em;
}
.amount {
  color: var(--fv-primary);
  display: flex;
  align-items: baseline;
  justify-content: center;
  gap: 3px;
}
.amount .cur {
  font-size: 20px;
  font-weight: 800;
}
.amount .val {
  font-size: 42px;
  font-weight: 850;
  letter-spacing: -0.03em;
  line-height: 1.1;
}

.ring-row {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 10px 0 14px;
}
.ring {
  position: relative;
  width: 88px;
  height: 88px;
  flex-shrink: 0;
}
.ring svg {
  width: 100%;
  height: 100%;
  transform: rotate(-90deg);
}
.ring-bg {
  fill: none;
  stroke: var(--fv-bg-soft);
  stroke-width: 8;
}
.ring-fg {
  fill: none;
  stroke: var(--fv-primary);
  stroke-width: 8;
  stroke-linecap: round;
  transition: stroke-dashoffset 0.9s linear;
}
.ring.urgent .ring-fg {
  stroke: var(--fv-red);
}
.ring-text {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}
.ring-text .time {
  font-size: 17px;
  font-weight: 800;
  color: var(--fv-text);
}
.ring.urgent .time {
  color: var(--fv-red);
  animation: blink 1s step-end infinite;
}
@keyframes blink {
  50% { opacity: 0.45; }
}
.ring-label {
  font-size: 10px;
  color: var(--fv-text-3);
  margin-top: 1px;
}
.ring-tip {
  font-size: 12px;
  color: var(--fv-text-2);
  line-height: 1.75;
}
.ring-tip b {
  color: var(--fv-red);
}

.kv {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  padding: 9px 0;
  border-top: 1px dashed var(--fv-border);
  font-size: 12.5px;
}
.kv .k {
  color: var(--fv-text-3);
}
.kv .v {
  color: var(--fv-text);
  word-break: break-all;
  text-align: right;
}

.receipt-foot {
  display: flex;
  gap: 10px;
  padding: 14px 22px 18px;
  border: 1px solid var(--fv-border);
  border-top: 2px dashed var(--fv-border-strong);
  border-radius: 0 0 var(--fv-radius-lg) var(--fv-radius-lg);
  background: var(--fv-surface-2);
}
.btn {
  flex: 1;
  height: 40px;
  border-radius: var(--fv-radius);
  font-family: inherit;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
  border: 1px solid var(--fv-border);
  background: var(--fv-surface);
  color: var(--fv-text-2);
  transition: transform var(--fv-trans-fast), box-shadow var(--fv-trans-fast), filter var(--fv-trans-fast);
}
.btn.primary {
  border: none;
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  box-shadow: var(--fv-glass-highlight), var(--fv-shadow-primary);
}
.btn.primary:hover:not(:disabled) {
  transform: translateY(-1px);
  filter: brightness(1.05);
}
.btn.primary:disabled {
  opacity: 0.7;
  cursor: wait;
}
.btn.ghost:hover {
  color: var(--fv-text);
  border-color: var(--fv-border-strong);
}
</style>
