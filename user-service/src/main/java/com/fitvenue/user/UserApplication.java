package com.fitvenue.user;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 用户服务启动类：注册登录、JWT 签发、运动打卡、信用分
 */
@SpringBootApplication
@MapperScan("com.fitvenue.user.mapper")
public class UserApplication {

    /**
     * 启动入口：端口 8101，注册到 Nacos（fitvenue-user），
     * Feign 客户端扫描 com.fitvenue.api.feign，Mapper 扫描本服务 mapper 包
     */
    public static void main(String[] args) {
        SpringApplication.run(UserApplication.class, args);
    }
}