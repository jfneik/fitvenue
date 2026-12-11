package com.fitvenue.user.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fitvenue.api.dto.UserDTO;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.user.dto.UpdateUserDTO;
import com.fitvenue.user.entity.User;
import com.fitvenue.user.mapper.UserMapper;
import com.fitvenue.user.vo.UserVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 用户信息服务：个人信息查询/更新、内部接口的用户查询与信用分调整
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserMapper userMapper;
    private final AuthService authService;

    /**
     * 当前用户详情（/api/user/me）：查不到说明 token 与库不一致（如被删号），抛 USER_NOT_FOUND
     */
    public UserVO getMe(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        return authService.toVO(user);
    }

    /**
     * 修改个人信息：部分更新 DTO 中非 null 字段；校验非空昵称与目标用户存在性
     */
    public void updateMe(Long userId, UpdateUserDTO dto) {
        String nickname = dto.getNickname();
        if (nickname != null) {
            nickname = nickname.trim();
            if (nickname.isEmpty()) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "昵称不能为空白");
            }
        }
        User user = new User();
        user.setId(userId);
        user.setNickname(nickname);
        user.setAvatar(dto.getAvatar());
        user.setGender(dto.getGender());
        int updated = userMapper.updateById(user);
        if (updated == 0) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        log.info("用户信息更新 userId={}", userId);
    }

    /**
     * 内部接口：单用户查询（供 order-service 核销加分、拼场信用分校验等场景）
     */
    public UserDTO getDTO(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        return toDTO(user);
    }

    /**
     * 内部接口：批量查询，返回 Map<userId, UserDTO>
     */
    public Map<Long, UserDTO> batchGetDTO(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> cleanIds = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (cleanIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<User> users = userMapper.selectBatchIds(cleanIds);
        return users.stream().collect(Collectors.toMap(User::getId, this::toDTO));
    }

    /**
     * 调整信用分（范围 0-200，单次幅度 [-100, 100]）
     */
    public void adjustCredit(Long userId, Integer delta, String reason) {
        if (delta == null || delta < -100 || delta > 100) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "单次信用分调整不能超过 100");
        }
        int updated = userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .set(User::getUpdatedAt, LocalDateTime.now())
                .setSql("credit_score = GREATEST(0, LEAST(200, credit_score + {0}))", delta));
        if (updated == 0) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        log.info("信用分调整 userId={} delta={} reason={}", userId, delta, reason);
    }

    /**
     * User → UserDTO 转换（跨服务传输体）：不含密码等敏感字段；
     * status 一并输出，调用方可做禁用用户的风控判断
     */
    public UserDTO toDTO(User user) {
        UserDTO dto = new UserDTO();
        dto.setId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setNickname(user.getNickname());
        dto.setPhone(user.getPhone());
        dto.setAvatar(user.getAvatar());
        dto.setRole(user.getRole());
        dto.setCreditScore(user.getCreditScore());
        dto.setStatus(user.getStatus());
        return dto;
    }
}