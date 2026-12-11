package com.fitvenue.order.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Sentinel 限流规则（代码定义，便于本地直接生效）。
 * 生产环境推荐通过 Nacos 数据源持久化规则 + Sentinel Dashboard 动态调整。
 */
@Slf4j
@Configuration
public class SentinelRuleConfig {

    /**
     * 启动时加载两条 QPS 流控规则：
     * createOrder=50（下单写链路，保护 Seata/DB/venue 锁位）、claimCoupon=100（领券读多写少，Redis 抗量）。
     * 代码定义保证本地直接生效；超限请求走各自 blockHandler 抛 TOO_MANY_REQUESTS。
     */
    @PostConstruct
    public void initFlowRules() {
        FlowRule createOrderRule = new FlowRule();
        createOrderRule.setResource("createOrder");
        createOrderRule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        // 下单接口 QPS 上限，超过直接触发 blockHandler（保护下游库存与 DB）
        createOrderRule.setCount(50);
        createOrderRule.setLimitApp("default");
        FlowRule claimRule = new FlowRule();
        claimRule.setResource("claimCoupon");
        claimRule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        claimRule.setCount(100);
        claimRule.setLimitApp("default");
        FlowRuleManager.loadRules(List.of(createOrderRule, claimRule));
        log.info("Sentinel 限流规则已加载: createOrder(QPS=50), claimCoupon(QPS=100)");
    }
}
