import request from '../utils/request'
import {uuid} from '../utils/format'

/** 订单模块接口（order-service），含拼场加入与管理端核销 */

/**
 * 下单（幂等，payload 需带 requestId）
 * 直订: {type:1, slotIds, couponId?, requestId}
 * 发起拼场: {type:2, slotIds, needNum, title, note, couponId?, requestId}
 */
export const createOrder = (data) => request.post('/api/order', data)

// 我的订单（分页）
export const myOrders = (params) => request.get('/api/order/my', {params})

// 订单详情（含明细、团信息）
export const orderDetail = (orderNo) => request.get(`/api/order/${orderNo}`)

// 模拟支付
export const payOrder = (orderNo) => request.post(`/api/order/${orderNo}/pay`)

// 取消订单（仅待支付）
export const cancelOrder = (orderNo) => request.post(`/api/order/${orderNo}/cancel`)

// 获取 6 位核销码（仅已支付）
export const getCheckinCode = (orderNo) => request.get(`/api/order/${orderNo}/checkin-code`)

// 加入拼场 → 创建成员待支付订单，返回订单号后走支付（requestId 为后端幂等键，必传）
export const joinGroup = (groupNo, couponId) =>
    request.post(`/api/order/group/${groupNo}/join`, {requestId: uuid(), couponId})

/* ================= 管理端（ADMIN） ================= */
// 核销 {code}
export const adminVerifyOrder = (code) => request.post('/api/admin/order/verify', {code})

// 全部订单分页
export const adminOrderPage = (params) => request.get('/api/admin/order/page', {params})

/**
 * 兼容处理下单返回值：后端可能直接返回订单号字符串，或 PayVO{orderNo, payAmountCents...}
 * 若拿不到金额则再查一次订单详情补齐
 */
export async function resolveCreatedOrder(res) {
    if (res && typeof res === 'object') {
        return {
            orderNo: String(res.orderNo ?? res.order_no ?? res.id ?? ''),
            payAmountCents: res.payAmountCents ?? res.pay_amount_cents ?? null
        }
    }
    const orderNo = String(res ?? '')
    if (!orderNo) return {orderNo: '', payAmountCents: null}
    try {
        const detail = await orderDetail(orderNo)
        return {orderNo, payAmountCents: detail?.payAmountCents ?? null}
    } catch {
        return {orderNo, payAmountCents: null}
    }
}