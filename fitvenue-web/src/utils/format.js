/**
 * 通用格式化工具：金额（分↔元）、时间截取、uuid、中文展示映射等
 * 约定：后端 Long 型 id 已序列化为字符串；金额字段 xxxCents 单位为分；
 *      LocalDateTime "yyyy-MM-dd HH:mm:ss"，日期 "yyyy-MM-dd"，时间 "HH:mm:ss"
 */

/**
 * 金额：分 → 元（保留两位小数字符串）
 */
export function centsToYuan(cents) {
    const n = Number(cents)
    return ((Number.isFinite(n) ? n : 0) / 100).toFixed(2)
}

/**
 * 金额：元 → 分（整数）
 */
export function yuanToCents(yuan) {
    const n = Number(yuan)
    if (!Number.isFinite(n)) return 0
    return Math.round(n * 100)
}

/**
 * 时间 "HH:mm:ss" → "HH:mm"
 */
export function timeShort(t) {
    if (!t) return ''
    return String(t).slice(0, 5)
}

/**
 * 日期时间 "yyyy-MM-dd HH:mm:ss" → "yyyy-MM-dd HH:mm"
 */
export function dateTimeShort(dt) {
    if (!dt) return ''
    return String(dt).slice(0, 16)
}

/**
 * 本地 Date → "yyyy-MM-dd"
 */
export function fmtDate(d = new Date()) {
    const y = d.getFullYear()
    const m = String(d.getMonth() + 1).padStart(2, '0')
    const day = String(d.getDate()).padStart(2, '0')
    return `${y}-${m}-${day}`
}

/**
 * 本地 Date → "yyyy-MM"
 */
export function fmtMonth(d = new Date()) {
    return fmtDate(d).slice(0, 7)
}

/**
 * 生成下单幂等 requestId（uuid）
 */
export function uuid() {
    if (typeof crypto !== 'undefined' && crypto.randomUUID) {
        return crypto.randomUUID()
    }
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
        const r = (Math.random() * 16) | 0
        const v = c === 'x' ? r : (r & 0x3) | 0x8
        return v.toString(16)
    })
}

/**
 * 中文展示映射
 */
export const SPORT_TYPE_MAP = { BADMINTON: '羽毛球', BASKETBALL: '篮球', TENNIS: '网球' }
export const SPORT_TYPE_OPTIONS = [
    { value: 'BADMINTON', label: '羽毛球' },
    { value: 'BASKETBALL', label: '篮球' },
    { value: 'TENNIS', label: '网球' }
]

// 订单状态：1待支付 2已支付 3已完成 4已取消 5已退款
export const ORDER_STATUS_MAP = { 1: '待支付', 2: '已支付', 3: '已完成', 4: '已取消', 5: '已退款' }
export const ORDER_STATUS_TAG = { 1: 'warning', 2: 'success', 3: 'primary', 4: 'info', 5: 'danger' }
// 订单类型：1直订 2拼场
export const ORDER_TYPE_MAP = { 1: '直订', 2: '拼场' }
export const ORDER_TYPE_TAG = { 1: '', 2: 'warning' }
// 时段状态：0可约 1锁定(待支付) 2已约 3不可用
export const SLOT_STATUS_TEXT = { 0: '可约', 1: '锁定', 2: '已约', 3: '不可用' }
// 用户优惠券状态：0未使用 1已使用 2已过期 3已锁定
export const COUPON_STATUS_MAP = { 0: '未使用', 1: '已使用', 2: '已过期', 3: '已锁定' }
export const COUPON_STATUS_TAG = { 0: 'success', 1: 'info', 2: 'danger', 3: 'warning' }
// 拼场团状态：0招募中 1已成团 2已失败 3已取消
export const GROUP_STATUS_MAP = { 0: '招募中', 1: '已成团', 2: '已失败', 3: '已取消' }
export const GROUP_STATUS_TAG = { 0: 'warning', 1: 'success', 2: 'info', 3: 'info' }
// 拼场成员状态：1已支付 2已退款
export const GROUP_MEMBER_STATUS_MAP = { 1: '已支付', 2: '已退款' }
export const GENDER_MAP = { 0: '未知', 1: '男', 2: '女' }
export const GENDER_OPTIONS = [
    { value: 0, label: '未知' },
    { value: 1, label: '男' },
    { value: 2, label: '女' }
]
// 场馆状态：0下架 1上架
export const VENUE_STATUS_MAP = { 0: '下架', 1: '上架' }

/**
 * 运动类型枚举 → 中文名；未知名原样返回，空值显示 "-"（场地列表/表格展示用）
 */
export function sportName(t) {
    return SPORT_TYPE_MAP[t] || t || '-'
}

/**
 * 订单状态码 → 中文文案；未知状态兜底为“未知状态x”，避免界面渲染 undefined
 */
export function orderStatusText(s) {
    return ORDER_STATUS_MAP[s] ?? `未知状态${s}`
}

/**
 * 订单类型码 → 中文文案（1直订 2拼场），未知值原样透传
 */
export function orderTypeText(t) {
    return ORDER_TYPE_MAP[t] ?? t
}

/**
 * 券面信息：main=面额/折扣主文案，sub=门槛副文案
 */
export function couponFace(t) {
    if (Number(t?.type) === 2) {
        const rate = Number(t?.discountRate || 0)
        return { main: rate ? `${(rate / 10).toFixed(1).replace(/\.0$/, '')}折` : '折扣券', sub: '无门槛' }
    }
    const th = Number(t?.thresholdCents || 0)
    const dis = Number(t?.discountCents || 0)
    return { main: `¥${centsToYuan(dis)}`, sub: th > 0 ? `满${centsToYuan(th)}可用` : '无门槛' }
}

/**
 * 券一句话描述，如 "¥10.00（满50.00可用）"、"8.5折（无门槛）"
 */
export function couponDesc(t) {
    const f = couponFace(t)
    return `${f.main}(${f.sub})`
}

/**
 * 前端估算优惠券可抵扣金额（分），仅用于展示，实际以后端计价为准
 */
export function couponDiscountCents(t, totalCents) {
    const total = Number(totalCents) || 0
    if (Number(t?.type) === 2) {
        const rate = Number(t?.discountRate || 100)
        return Math.max(0, total - Math.round((total * rate) / 100))
    }
    const th = Number(t?.thresholdCents || 0)
    const dis = Number(t?.discountCents || 0)
    if (total < th) return 0
    return Math.min(dis, total)
}

/**
 * 标签字符串/数组 → 数组（后端 tags 为逗号分隔存储，DTO 可能返回数组）
 */
export function tagsToArray(tags) {
    if(Array.isArray(tags)) return tags.filter(Boolean)
    if(typeof tags === 'string' && tags)
        return tags.split(',').map((s) => s.trim()).filter(Boolean)
    return []
}







