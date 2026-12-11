import request from '../utils/request'

/** 优惠券模块接口（order-service） */
// 领券中心（含剩余库存）
export const couponTemplates = () => request.get('/api/coupon/templates')

// 领券（秒杀，异步落库，返回"领取处理中"）
export const claimCoupon = (templateId) => request.post(`/api/coupon/${templateId}/claim`)

// 我的优惠券（含模板信息）
export const myCoupons = () => request.get('/api/coupon/mine')

// 下单可用券 ?totalCents=xxx（含最优推荐）
export const usableCoupons = (totalCents) => request.get('/api/coupon/usable', { params: { totalCents } })