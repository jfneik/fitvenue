package com.fitvenue.venue;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * 场馆服务启动类：场馆/场地/时段管理、Lua 抢场锁位、缓存、GEO、ES 搜索、评价、MinIO 图片
 */
@SpringBootApplication
@MapperScan("com.fitvenue.venue.mapper")
@EnableFeignClients(basePackages = "com.fitvenue.api.feign")
public class VenueApplication {

    /** Spring Boot 入口：装配后由各 Starter 自动化配置（数据源/Redis/ES/MQ/XXL-Job/Seata） */
    public static void main(String[] args) {
        SpringApplication.run(VenueApplication.class, args);
    }
}