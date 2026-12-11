package com.fitvenue.order.config;

import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * XXL-Job 执行器配置（admin 不可用时执行器仍可启动，只是任务不会调度）
 */
@Slf4j
@Configuration
public class XxlJobConfig {

    /**
     * 执行器注册到 admin 的地址列表
     */
    @Value("${xxl.job.admin.addresses}")
    private String adminAddresses;

    /**
     * 与 admin 通信的共享令牌
     */
    @Value("${xxl.job.accessToken}")
    private String accessToken;

    /**
     * 执行器应用名（admin 按它路由调度）
     */
    @Value("${xxl.job.executor.appname}")
    private String appname;

    /**
     * 执行器内嵌 server 端口
     */
    @Value("${xxl.job.executor.port}")
    private int port;

    /**
     * 任务执行日志路径
     */
    @Value("${xxl.job.executor.logpath}")
    private String logPath;

    /**
     * 执行日志保留天数
     */
    @Value("${xxl.job.executor.logretentiondays}")
    private int logRetentionDays;

    /**
     * XXL-Job 执行器 Bean：启动内嵌 server 与 admin 心跳注册；
     * @XxlJob 注解的任务处理器由该执行器扫描执行。
     * admin 暂不可用只影响调度，不影响服务启动与对外接口（本地开发的降级容忍）。
     */
    @Bean
    public XxlJobSpringExecutor xxlJobExecutor() {
        log.info(">>>>>>>>>>> xxl-job 执行器初始化 appname={} port={}", appname, port);
        XxlJobSpringExecutor executor = new XxlJobSpringExecutor();
        executor.setAdminAddresses(adminAddresses);
        executor.setAppname(appname);
        executor.setPort(port);
        executor.setAccessToken(accessToken);
        executor.setLogPath(logPath);
        executor.setLogRetentionDays(logRetentionDays);
        return executor;
    }
}
