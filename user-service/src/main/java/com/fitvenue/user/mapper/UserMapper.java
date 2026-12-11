package com.fitvenue.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitvenue.user.entity.User;

/**
 * t_user 表 Mapper（用户名查重、信用分 GREATEST/LEAST 钳制更新均走 Wrapper）
 */
public interface UserMapper extends BaseMapper<User> {
}