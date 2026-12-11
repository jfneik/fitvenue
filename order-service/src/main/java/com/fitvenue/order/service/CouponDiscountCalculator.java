package com.fitvenue.order.service;

import com.fitvenue.order.entity.CouponTemplate;

/**
 * 优惠券折扣计算工具（纯函数，无状态）。
 */
public final class CouponDiscountCalculator {

    private CouponDiscountCalculator() {
    }

    /**
     * 券是否可用于该订单金额
     */
    public static boolean matchable(CouponTemplate template, long totalCents) {
        if (template == null || template.getType() == null || totalCents < 0) {
            return false;
        }
        if (template.getType() == CouponTemplate.TYPE_FULL_REDUCTION) {
            return template.getThresholdCents() != null
                    && template.getDiscountCents() != null
                    && template.getDiscountCents() > 0
                    && totalCents >= template.getThresholdCents();
        }
        if (template.getType() == CouponTemplate.TYPE_DISCOUNT) {
            Integer rate = template.getDiscountRate();
            return rate != null && rate > 0 && rate < 100 && totalCents > 0;
        }
        return false;
    }

    /**
     * 计算优惠金额（非负）。满减：减 discountCents 但不超过订单额；折扣：向下取整
     */
    public static long calc(CouponTemplate template, long totalCents) {
        if (!matchable(template, totalCents)) {
            return 0L;
        }
        if (template.getType() == CouponTemplate.TYPE_FULL_REDUCTION) {
            return Math.min(template.getDiscountCents(), totalCents);
        }
        return Math.max(0L, totalCents * (100L - template.getDiscountRate()) / 100L);
    }
}
