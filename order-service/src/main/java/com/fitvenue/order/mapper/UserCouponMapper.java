package com.fitvenue.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitvenue.order.entity.UserCoupon;

/**
 * t_user_coupon 表 Mapper（锁定/退回/核销/过期全部为状态机 CAS 更新）
 */
public interface UserCouponMapper extends BaseMapper<UserCoupon> {
}