package com.fitvenue.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitvenue.order.entity.CouponTemplate;

/**
 * t_coupon_template 表 Mapper（onClaimed 的库存 CAS 扣减走 update(null, wrapper)）
 */
public interface CouponTemplateMapper extends BaseMapper<CouponTemplate> {
}