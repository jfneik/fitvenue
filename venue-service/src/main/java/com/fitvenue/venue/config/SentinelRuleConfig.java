package com.fitvenue.venue.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Sentinel 限流规则配置：启动时以代码方式定义 FlowRule（资源 venueDetail，QPS 100）。
 * 注意：代码方式加载的规则仅保存在内存中，应用重启即丢失；
 * 生产环境应引入 sentinel-datasource-nacos 数据源，将规则持久化到 Nacos 配置中心，
 * 实现"配置中心下发 → 监听推送 → 规则热更新"的持久化链路（此处为演示用的最小实现）。
 */
@Slf4j
@Configuration
public class SentinelRuleConfig {

    /** 场馆详情资源名（与 VenueController 上的 @SentinelResource value 对应） */
    public static final String RESOURCE_VENUE_DETAIL = "venueDetail";

    /**
     * 启动时加载限流规则：venueDetail 资源 QPS 100（超出走 VenueController.venueDetailBlock 降级）。
     * 仅内存生效，重启丢失——生产应换 Nacos 数据源持久化（见类注释）
     */
    @PostConstruct
    public void initFlowRules() {
        FlowRule rule = new FlowRule();
        rule.setResource(RESOURCE_VENUE_DETAIL);
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(100);
        FlowRuleManager.loadRules(List.of(rule));
        log.info("Sentinel 限流规则加载完成：resource={}, grade=QPS, count=100（生产应持久化到 Nacos）", RESOURCE_VENUE_DETAIL);
    }
}