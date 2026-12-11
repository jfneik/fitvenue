package com.fitvenue.common.mybatis;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 公共配置（经 AutoConfiguration.imports 自动装配）：
 * 统一注册分页插件与审计字段自动填充器，三个业务服务共享同一套行为。
 * {@code @ConditionalOnClass} 保证只有引入了 MyBatis-Plus 依赖的服务才装配。
 */
@Configuration
@ConditionalOnClass(MybatisPlusInterceptor.class)
public class MybatisPlusCommonConfig {

    /**
     * MP 核心拦截器，当前只挂了 MySQL 方言的分页内嵌拦截器（Page 分页自动拼 LIMIT 与 count）。
     * maxLimit=100：全项目分页单页上限——防止 size 传负数/超大值导致跳过 LIMIT 全表返回（分页接口的通用兜底）。
     * 注意 inner interceptor 有顺序语义：若日后增加乐观锁等插件，分页插件应加在最后。
     * {@code @ConditionalOnMissingBean} 允许某个服务按需自定义覆盖，common 不抢占。
     */
    @Bean
    @ConditionalOnMissingBean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.MYSQL);
        pagination.setMaxLimit(100L);
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }

    /**
     * 注册 created_at/updated_at 自动填充器，配合 BaseEntity 上声明的 fill 策略生效；
     * 同样允许服务级 Bean 覆盖。
     */
    @Bean
    @ConditionalOnMissingBean
    public MyMetaObjectHandler myMetaObjectHandler() {
        return new MyMetaObjectHandler();
    }
}