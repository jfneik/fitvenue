package com.fitvenue.common.config;

import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.format.DateTimeFormatter;

/**
 * Jackson 全局配置（经 AutoConfiguration.imports 自动装配，作用于各服务的 HTTP 消息转换器）：
 * 1. Long 序列化为字符串——订单/团等交易主键用雪花算法生成（19 位，最大约 9.2e18），
 *    超过 JS Number 的安全整数范围（2^53-1），前端 parseInt 会丢失末几位导致数据错乱；
 *    统一转成字符串传给前端是最简单可靠的做法，同时包装类型 Long 与基本类型 long 都要覆盖。
 * 2. 时间统一格式：yyyy-MM-dd HH:mm:ss / yyyy-MM-dd / HH:mm:ss，
 *    避免默认输出 ISO 格式带字母 T、前端需要二次转换的问题。
 */
@Configuration
public class JacksonConfig {

    /** 全局日期时间格式（序列化与反序列化共用） */
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** 全局日期格式 */
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    /** 全局时间格式 */
    public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    /**
     * 定制 Spring Boot 默认 ObjectMapper：注册 Long→String 序列化器与 java.time 类型
     * 的统一格式转换器。用 Builder Customizer 而非整体替换 ObjectMapper，
     * 保留 Boot 的其他默认行为（如模块注册、未知属性处理）。
     */
    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonCustomizer() {
        return builder -> builder
                .serializerByType(Long.class, ToStringSerializer.instance)
                .serializerByType(Long.TYPE, ToStringSerializer.instance)
                .serializers(
                        new LocalDateTimeSerializer(DATE_TIME),
                        new LocalDateSerializer(DATE),
                        new LocalTimeSerializer(TIME))
                .deserializers(
                        new LocalDateTimeDeserializer(DATE_TIME),
                        new LocalDateDeserializer(DATE),
                        new LocalTimeDeserializer(TIME));
    }
}