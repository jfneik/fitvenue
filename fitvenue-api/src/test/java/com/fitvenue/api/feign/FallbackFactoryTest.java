package com.fitvenue.api.feign;

import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FallbackFactoryTest {

    @Test
    @DisplayName("三个 Feign 降级工厂在 cause 为空或非空时均快速失败抛 REMOTE_ERROR")
    void shouldFailFastWithRemoteErrorEvenWhenCauseIsNull() {
        UserClient userClient = new UserClientFallbackFactory().create(null);
        BusinessException e1 = assertThrows(BusinessException.class, () -> userClient.getUser(1L));
        assertEquals(ErrorCode.REMOTE_ERROR.getCode(), e1.getCode());

        VenueClient venueClient = new VenueClientFallbackFactory().create(new RuntimeException("timeout"));
        BusinessException e2 = assertThrows(BusinessException.class, () -> venueClient.listSlots(List.of(1L)));
        assertEquals(ErrorCode.REMOTE_ERROR.getCode(), e2.getCode());

        OrderClient orderClient = new OrderClientFallbackFactory().create(null);
        BusinessException e3 = assertThrows(BusinessException.class, () -> orderClient.completedExists(1L, 2L));
        assertEquals(ErrorCode.REMOTE_ERROR.getCode(), e3.getCode());
    }
}
