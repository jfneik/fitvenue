package com.fitvenue.user.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.user.dto.UpdateUserDTO;
import com.fitvenue.user.entity.User;
import com.fitvenue.user.mapper.UserMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @BeforeAll
    static void initMpLambdaCache() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), User.class);
    }

    @Mock
    private UserMapper userMapper;
    @Mock
    private AuthService authService;
    @InjectMocks
    private UserService userService;

    @Test
    @DisplayName("batchGetDTO 空列表直接返回空 Map，不触发 IN () SQL")
    void shouldReturnEmptyMapWithoutQueryingForEmptyIds() {
        assertTrue(userService.batchGetDTO(Collections.emptyList()).isEmpty());
        assertTrue(userService.batchGetDTO(null).isEmpty());
        verify(userMapper, never()).selectBatchIds(any());
    }

    @Test
    @DisplayName("adjustCredit 拦截 Integer.MIN_VALUE 溢出与越界增量")
    void shouldRejectOverflowAndOutOfRangeCreditDelta() {
        for (Integer bad : new Integer[]{null, Integer.MIN_VALUE, -101, 101}) {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> userService.adjustCredit(1L, bad, "test"));
            assertEquals(ErrorCode.PARAM_ERROR.getCode(), ex.getCode());
        }
        verify(userMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("adjustCredit 目标用户不存在时抛 USER_NOT_FOUND")
    void shouldThrowUserNotFoundWhenAdjustAffectsZeroRows() {
        when(userMapper.update(any(), any())).thenReturn(0);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> userService.adjustCredit(999L, 5, "checkin"));
        assertEquals(ErrorCode.USER_NOT_FOUND.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("updateMe 拒绝纯空白昵称")
    void shouldRejectBlankNickname() {
        UpdateUserDTO dto = new UpdateUserDTO();
        dto.setNickname("   ");
        BusinessException ex = assertThrows(BusinessException.class, () -> userService.updateMe(1L, dto));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), ex.getCode());
        verify(userMapper, never()).updateById(any(User.class));
    }
}
