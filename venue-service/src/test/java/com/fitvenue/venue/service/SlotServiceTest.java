package com.fitvenue.venue.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fitvenue.api.dto.LockSlotsDTO;
import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.venue.entity.TimeSlot;
import com.fitvenue.venue.entity.Venue;
import com.fitvenue.venue.mapper.CourtMapper;
import com.fitvenue.venue.mapper.TimeSlotMapper;
import com.fitvenue.venue.mapper.VenueMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SlotServiceTest {

    @BeforeAll
    static void initMpLambdaCache() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), TimeSlot.class);
    }

    @Mock
    private TimeSlotMapper timeSlotMapper;
    @Mock
    private CourtMapper courtMapper;
    @Mock
    private VenueMapper venueMapper;
    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private RocketMQTemplate rocketMQTemplate;
    @InjectMocks
    private SlotService slotService;

    @Test
    @DisplayName("过去日期的时段下单返回 SLOT_EXPIRED 而非 SLOT_CONFLICT")
    void shouldThrowSlotExpiredForPastDate() {
        TimeSlot past = new TimeSlot();
        past.setId(1L);
        past.setVenueId(10L);
        past.setStatus(0);
        past.setSlotDate(LocalDate.now().minusDays(1));
        past.setStartTime(LocalTime.of(10, 0));
        when(timeSlotMapper.selectBatchIds(List.of(1L))).thenReturn(List.of(past));

        LockSlotsDTO dto = new LockSlotsDTO();
        dto.setOrderNo("FV1");
        dto.setUserId(1L);
        dto.setSlotIds(List.of(1L));

        BusinessException ex = assertThrows(BusinessException.class, () -> slotService.lockSlots(dto));
        assertEquals(ErrorCode.SLOT_EXPIRED.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("CAS 锁位失败时按真实 DB 状态恢复 Redis，绝不把已预约时段错写为可约")
    void shouldRestoreRedisFromDbStateOnCasFailure() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        TimeSlot s1 = new TimeSlot();
        s1.setId(1L);
        s1.setVenueId(10L);
        s1.setStatus(0);
        s1.setSlotDate(tomorrow);
        s1.setStartTime(LocalTime.of(10, 0));

        TimeSlot s2 = new TimeSlot();
        s2.setId(2L);
        s2.setVenueId(10L);
        s2.setStatus(0);
        s2.setSlotDate(tomorrow);
        s2.setStartTime(LocalTime.of(11, 0));

        TimeSlot s2Booked = new TimeSlot();
        s2Booked.setId(2L);
        s2Booked.setStatus(2);

        Venue venue = new Venue();
        venue.setId(10L);
        venue.setStatus(1);

        when(timeSlotMapper.selectBatchIds(List.of(1L, 2L)))
                .thenReturn(List.of(s1, s2))
                .thenReturn(List.of(s1, s2Booked));
        when(venueMapper.selectById(10L)).thenReturn(venue);
        when(stringRedisTemplate.execute(any(), anyList(), any())).thenReturn(1L);
        when(timeSlotMapper.update(any(), any())).thenReturn(1);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);

        LockSlotsDTO dto = new LockSlotsDTO();
        dto.setOrderNo("FV2");
        dto.setUserId(1L);
        dto.setSlotIds(List.of(1L, 2L));

        BusinessException ex = assertThrows(BusinessException.class, () -> slotService.lockSlots(dto));
        assertEquals(ErrorCode.SLOT_CONFLICT.getCode(), ex.getCode());

        String key1 = String.format(RedisKeyConstants.SLOT_STATUS, 1L);
        String key2 = String.format(RedisKeyConstants.SLOT_STATUS, 2L);
        verify(stringRedisTemplate).delete(key1);
        verify(valueOps).set(eq(key2), eq("3"), eq(Duration.ofDays(7)));
        verify(valueOps, never()).set(eq(key2), eq("1"), any(Duration.class));
    }
}
