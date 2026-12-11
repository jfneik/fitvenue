package com.fitvenue.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitvenue.order.entity.BookingGroup;

/**
 * t_booking_group 表 Mapper（成团人数自增/状态机 CAS 均通过 update(null, wrapper) 完成）
 */
public interface BookingGroupMapper extends BaseMapper<BookingGroup> {
}