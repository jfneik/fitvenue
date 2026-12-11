package com.fitvenue.order.service;

import com.fitvenue.order.entity.CouponTemplate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 优惠券计价单元测试（纯函数，不依赖任何中间件）
 */
public class CouponDiscountCalculatorTest {

    /**
     * 构造满减券模板：满 threshold 分减 discount 分
     */
    private CouponTemplate fullReduction(long threshold, long discount) {
        CouponTemplate t = new CouponTemplate();
        t.setType(CouponTemplate.TYPE_FULL_REDUCTION);
        t.setThresholdCents(threshold);
        t.setDiscountCents(discount);
        return t;
    }

    /**
     * 构造折扣券模板
     */
    private CouponTemplate discount(int rate) {
        CouponTemplate t = new CouponTemplate();
        t.setType(CouponTemplate.TYPE_DISCOUNT);
        t.setDiscountRate(rate);
        return t;
    }

    @Test
    @DisplayName("满减券：订单恰好等于门槛（等号达标），立减 800 分")
    void shouldApplyFullReductionAtThreshold() {
        CouponTemplate t = fullReduction(5000, 800);
        assertTrue(CouponDiscountCalculator.matchable(t, 5000));
        assertEquals(800, CouponDiscountCalculator.calc(t, 5000));
    }

    @Test
    @DisplayName("满减券：差 1 分未达门槛，不可用且优惠为 0")
    void shouldRejectBelowThreshold() {
        CouponTemplate t = fullReduction(5000, 800);
        assertFalse(CouponDiscountCalculator.matchable(t, 4999));
        assertEquals(0, CouponDiscountCalculator.calc(t, 4999));
    }

    @Test
    @DisplayName("满减券：优惠钳制为订单金额，最多减到 0 元单，不允许负数应付")
    void shouldClampDiscountToOrderAmount() {
        CouponTemplate t = fullReduction(100, 800);
        assertEquals(100, CouponDiscountCalculator.calc(t, 100));
    }

    @Test
    @DisplayName("折扣券：8.5 折按 total*(100-rate)/100 向下取整")
    void shouldFloorDiscountAmount() {
        CouponTemplate t = discount(85);
        assertEquals(1851, CouponDiscountCalculator.calc(t, 12345));
    }

    @Test
    @DisplayName("折扣券：0 折（无意义）与 100 折（白送）均判为不可用")
    void shouldRejectInvalidDiscountRate() {
        assertFalse(CouponDiscountCalculator.matchable(discount(0), 1000));
        assertFalse(CouponDiscountCalculator.matchable(discount(100), 1000));
    }

    @Test
    @DisplayName("满减券：门槛为空时判为不可用")
    void shouldRejectNullThreshold() {
        CouponTemplate t = new CouponTemplate();
        t.setType(CouponTemplate.TYPE_FULL_REDUCTION);
        t.setDiscountCents(500L);

        assertFalse(CouponDiscountCalculator.matchable(t, 10000));
        assertEquals(0, CouponDiscountCalculator.calc(t, 10000));
    }

    @Test
    @DisplayName("折扣券：折扣率为空时判为不可用")
    void shouldRejectNullDiscountRate() {
        CouponTemplate t = new CouponTemplate();
        t.setType(CouponTemplate.TYPE_DISCOUNT);

        assertFalse(CouponDiscountCalculator.matchable(t, 10000));
        assertEquals(0, CouponDiscountCalculator.calc(t, 10000));
    }

    @Test
    @DisplayName("满减券：0 元订单的优惠钳制为 0，不产生负数")
    void shouldNotProduceNegativeDiscountOnZeroAmount() {
        CouponTemplate t = fullReduction(0, 500);

        assertTrue(CouponDiscountCalculator.matchable(t, 0));
        assertEquals(0, CouponDiscountCalculator.calc(t, 0));
    }

    @Test
    @DisplayName("负数订单金额或 null 模板均不可用且优惠为 0")
    void shouldRejectNegativeAmountAndNullTemplate() {
        assertFalse(CouponDiscountCalculator.matchable(null, 1000));
        assertEquals(0, CouponDiscountCalculator.calc(null, 1000));
        assertFalse(CouponDiscountCalculator.matchable(discount(85), -1000));
        assertEquals(0, CouponDiscountCalculator.calc(discount(85), -1000));
        assertFalse(CouponDiscountCalculator.matchable(fullReduction(0, 500), -1));
        assertEquals(0, CouponDiscountCalculator.calc(fullReduction(0, 500), -1));
    }
}
