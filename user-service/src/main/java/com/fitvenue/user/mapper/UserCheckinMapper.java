package com.fitvenue.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitvenue.user.entity.UserCheckin;

/**
 * t_checkin 表 Mapper（打卡落库与累计天数统计；唯一键 (user_id, checkin_date) 防重复）
 */
public interface UserCheckinMapper extends BaseMapper<UserCheckin> {
}