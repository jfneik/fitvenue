package com.fitvenue.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitvenue.order.entity.Order;

/**
 * t_order 表 Mapper（MyBatis-Plus 通用 CRUD + Wrapper 条件构造，状态机 CAS 更新走 update(null, wrapper)）
 */
public interface OrderMapper extends BaseMapper<Order> {
}