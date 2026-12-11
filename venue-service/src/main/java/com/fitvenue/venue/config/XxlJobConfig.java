package com.fitvenue.venue.config;

import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * XXL-Job 执行器配置：注册到 xxl-job-admin，承载时段生成（slotGenerateJob）、
 * 时段对账（slotReconcileJob）、ES 全量同步（esSyncJob）三个任务
 */
@Slf4j
@Configuration
public class XxlJobConfig {

    /** 调度中心地址，如 http://localhost:8080/xxl-job-admin */
    @Value("${xxl.job.admin.addresses}")
    private String adminAddresses;

    /** 与 admin 端一致的通信令牌（双向鉴权） */
    @Value("${xxl.job.accessToken}")
    private String accessToken;

    /** 执行器 appname（同一执行器集群共享） */
    @Value("${xxl.job.executor.appname}")
    private String appname;

    /** 执行器内嵌 HTTP server 端口（admin 回调触发用） */
    @Value("${xxl.job.executor.port}")
    private int port;

    /** 任务执行日志路径 */
    @Value("${xxl.job.executor.logpath}")
    private String logPath;

    /** 任务执行日志保留天数（-1 永久） */
    @Value("${xxl.job.executor.logretentiondays}")
    private int logRetentionDays;

    /**
     * XXL-Job 执行器 Bean：内嵌 HTTP server（端口 xxl.job.executor.port）与 admin 端心跳注册，
     * 触发调度后按 @XxlJob 注解的方法名路由到本地任务；accessToken 用于 admin 与执行器双向鉴权
     */
    @Bean
    public XxlJobSpringExecutor xxlJobExecutor() {
        log.info("初始化 XXL-Job 执行器 appname={}, admin={}", appname, adminAddresses);
        XxlJobSpringExecutor executor = new XxlJobSpringExecutor();
        executor.setAdminAddresses(adminAddresses);
        executor.setAppname(appname);
        executor.setAccessToken(accessToken);
        executor.setPort(port);
        executor.setLogPath(logPath);
        executor.setLogRetentionDays(logRetentionDays);
        return executor;
    }
}