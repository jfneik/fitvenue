package com.fitvenue.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitvenue.order.entity.OrderItem;

/**
 * t_order_item 表 Mapper（下单批量写明细、详情按 order_no 查询）
 */
public interface OrderItemMapper extends BaseMapper<OrderItem> {
}