package com.fitvenue.order;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * 订单服务启动类：下单(Seata)、模拟支付、延迟关单、拼场成团、优惠券秒杀、核销
 */
@SpringBootApplication
@MapperScan("com.fitvenue.order.mapper")
@EnableFeignClients(basePackages = "com.fitvenue.api.feign")
public class OrderApplication {

    /**
     * 启动入口：端口 8103，注册到 Nacos（fitvenue-order），
     * Feign 客户端扫描 com.fitvenue.api.feign，Mapper 扫描本服务 mapper 包
     */
    public static void main(String[] args) {
        SpringApplication.run(OrderApplication.class, args);
    }
}