package com.fitvenue.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitvenue.order.entity.GroupMember;

/**
 * t_group_member 表 Mapper（唯一键 group_id+user_id 的冲突由调用方捕获 DuplicateKeyException 处理）
 */
public interface GroupMemberMapper extends BaseMapper<GroupMember> {
}