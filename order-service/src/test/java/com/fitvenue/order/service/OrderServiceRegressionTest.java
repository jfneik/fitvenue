package com.fitvenue.order.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fitvenue.api.feign.UserClient;
import com.fitvenue.api.feign.VenueClient;
import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.common.context.UserContext;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.Result;
import com.fitvenue.order.entity.BookingGroup;
import com.fitvenue.order.entity.Order;
import com.fitvenue.order.mapper.OrderItemMapper;
import com.fitvenue.order.mapper.OrderMapper;
import com.fitvenue.order.mapper.PaymentRecordMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceRegressionTest {

    @BeforeAll
    static void initMpLambdaCache() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Order.class);
    }

    @Mock
    private OrderMapper orderMapper;
    @Mock
    private OrderItemMapper orderItemMapper;
    @Mock
    private PaymentRecordMapper paymentRecordMapper;
    @Mock
    private CouponService couponService;
    @Mock
    private GroupService groupService;
    @Mock
    private VenueClient venueClient;
    @Mock
    private UserClient userClient;
    @Mock
    private RedissonClient redissonClient;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private RocketMQTemplate rocketMQTemplate;
    @Mock
    private TransactionTemplate transactionTemplate;
    @InjectMocks
    private OrderService orderService;

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    @DisplayName("发起人取消拼场单即使 groupId 非空也必须联动取消拼场团")
    void shouldCancelGroupWhenInitiatorCancelsOrderWithGroupId() {
        Order order = new Order();
        order.setOrderNo("FV100");
        order.setUserId(1L);
        order.setType(Order.TYPE_GROUP);
        order.setGroupId(9001L);
        order.setStatus(Order.STATUS_UNPAID);

        when(orderMapper.selectOne(any())).thenReturn(order);
        when(venueClient.releaseSlots("FV100")).thenReturn(Result.ok());
        when(orderMapper.update(any(), any())).thenReturn(1);

        orderService.cancelInTx("FV100", 1L);

        verify(groupService).cancelGroupWhenInitiatorTimeout("FV100");
    }

    @Test
    @DisplayName("发起人超时关单即使 groupId 非空也必须联动取消拼场团")
    void shouldCancelGroupWhenInitiatorOrderTimesOut() {
        Order order = new Order();
        order.setOrderNo("FV101");
        order.setUserId(1L);
        order.setType(Order.TYPE_GROUP);
        order.setGroupId(9002L);
        order.setStatus(Order.STATUS_UNPAID);

        when(orderMapper.selectOne(any())).thenReturn(order);
        when(venueClient.releaseSlots("FV101")).thenReturn(Result.ok());
        when(orderMapper.update(any(), any())).thenReturn(1);

        orderService.closeInTx("FV101", "mq-delay");

        verify(groupService).cancelGroupWhenInitiatorTimeout("FV101");
    }

    @Test
    @DisplayName("未成团的拼场订单禁止生成核销码与核销")
    void shouldBlockCheckinCodeAndVerifyForUnformedGroupOrder() {
        UserContext.set(1L, "alice", "USER");
        Order order = new Order();
        order.setOrderNo("FV200");
        order.setUserId(1L);
        order.setType(Order.TYPE_GROUP);
        order.setGroupId(9003L);
        order.setStatus(Order.STATUS_PAID);

        BookingGroup forming = new BookingGroup();
        forming.setId(9003L);
        forming.setStatus(BookingGroup.STATUS_FORMING);

        when(orderMapper.selectOne(any())).thenReturn(order);
        when(groupService.getByNo("9003")).thenReturn(forming);

        BusinessException e1 = assertThrows(BusinessException.class,
                () -> orderService.generateCheckinCode("FV200"));
        assertEquals(ErrorCode.GROUP_STATUS_ERROR.getCode(), e1.getCode());

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(String.format(RedisKeyConstants.CHECKIN_CODE, "123456"))).thenReturn("FV200");

        BusinessException e2 = assertThrows(BusinessException.class,
                () -> orderService.verifyInTx("123456"));
        assertEquals(ErrorCode.GROUP_STATUS_ERROR.getCode(), e2.getCode());
    }
}
