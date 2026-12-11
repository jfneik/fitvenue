package com.fitvenue.api.feign;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.context.annotation.Bean;

/** Feign 降级工厂自动配置 */
@AutoConfiguration
@ConditionalOnClass(FallbackFactory.class)
public class FeignFallbackAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public UserClientFallbackFactory userClientFallbackFactory() {
        return new UserClientFallbackFactory();
    }

    @Bean
    @ConditionalOnMissingBean
    public VenueClientFallbackFactory venueClientFallbackFactory() {
        return new VenueClientFallbackFactory();
    }

    @Bean
    @ConditionalOnMissingBean
    public OrderClientFallbackFactory orderClientFallbackFactory() {
        return new OrderClientFallbackFactory();
    }
}
