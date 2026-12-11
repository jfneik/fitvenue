package com.fitvenue.order.service;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fitvenue.order.entity.CouponTemplate;
import com.fitvenue.order.entity.UserCoupon;
import com.fitvenue.order.mapper.CouponTemplateMapper;
import com.fitvenue.order.mapper.UserCouponMapper;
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

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CouponServiceRegressionTest {

    @BeforeAll
    static void initMpLambdaCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, CouponTemplate.class);
        TableInfoHelper.initTableInfo(assistant, UserCoupon.class);
    }

    @Mock
    private CouponTemplateMapper templateMapper;
    @Mock
    private UserCouponMapper userCouponMapper;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private RocketMQTemplate rocketMQTemplate;
    @InjectMocks
    private CouponService couponService;

    @Test
    @DisplayName("无券用户调用 mine() 不触发空 IN () 查询")
    void shouldReturnEmptyWhenUserHasNoCoupons() {
        when(userCouponMapper.selectList(any())).thenReturn(List.of());

        assertTrue(couponService.mine(1L).isEmpty());
        verify(templateMapper, never()).selectBatchIds(any());
    }

    @Test
    @DisplayName("Sentinel blockHandler 注解名与实际方法名严格匹配")
    void shouldMatchSentinelBlockHandlerMethodName() throws Exception {
        Method claim = CouponService.class.getMethod("claim", Long.class, Long.class);
        SentinelResource ann = claim.getAnnotation(SentinelResource.class);
        assertNotNull(ann);
        assertEquals("claimBlockHandler", ann.blockHandler());
        Method handler = CouponService.class.getMethod(ann.blockHandler(), Long.class, Long.class, BlockException.class);
        assertNotNull(handler);
    }

    @Test
    @DisplayName("expireStaleCoupons 对已结束活动批量标记过期券")
    void shouldUpdateExpiredCouponsWhenEndedTemplatesExist() {
        CouponTemplate ended = new CouponTemplate();
        ended.setId(88L);
        when(templateMapper.selectList(any())).thenReturn(List.of(ended));

        couponService.expireStaleCoupons();

        verify(userCouponMapper).update(any(), any());
    }
}
