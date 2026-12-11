package com.fitvenue.common.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.Result;

/**
 * JSON 与 Result 解包工具（私有构造 + 全静态方法，不可实例化）。
 * 内部 ObjectMapper 独立于 Spring MVC 的实例：注册了 JavaTimeModule 并关闭时间戳格式，
 * 反序列化忽略未知字段——主要供网关直接输出 JSON 与 MQ 消息序列化等非 MVC 场景使用。
 */
public final class JsonUtils {

    /** 共享的单例 MAPPER：ObjectMapper 线程安全（配置完成后），全项目复用一份 */
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private JsonUtils() {
    }

    /**
     * 序列化为 JSON 字符串。序列化失败属于程序 bug（如不可序列化对象）而非用户输入问题，
     * 故转成 SYSTEM_ERROR 业务异常向上抛，由 GlobalExceptionHandler 兜底
     */
    public static String toJson(Object obj) {
        try {
            return MAPPER.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "JSON 序列化失败");
        }
    }

    /**
     * 反序列化为指定类型。解析失败同样视为系统级异常（消息体由我们自己生产）；
     * 未知字段已被 MAPPER 忽略，消息体加字段不会导致旧消费者反序列化失败
     */
    public static <T> T parse(String json, Class<T> clazz) {
        try {
            return MAPPER.readValue(json, clazz);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "JSON 反序列化失败");
        }
    }

    /**
     * 解包 Feign 响应：code != 0 时抛业务异常，成功返回 data。
     *
     * <p>这是 Feign 调用约定（docs/design.md 的 Feign 响应约定）的标准出口：Feign 接口返回的是
     * Result 外壳，调用方若直接取 getData() 会把失败响应当成功继续往下走（数据为 null 引发
     * 二次 NPE）。本方法强制调用方面对失败：远程返回的业务错误码（如 SLOT_CONFLICT）与文案
     * 原样抛成 BusinessException，由本服务 GlobalExceptionHandler 转成同结构的 Result，
     * 实现<b>错误码与提示跨服务透传</b>——下单时"手慢了，时段刚被抢完"就是从这里从
     * venue-service 传到用户端的。
     *
     * @param result 远程服务返回的 Result 外壳，可为 null（Feign 异常后手工构造的场景）
     * @throws BusinessException result 为 null 抛 REMOTE_ERROR；code!=0 时携带远程原始 code/msg
     */
    public static <T> T getData(Result<T> result) {
        if (result == null) {
            throw new BusinessException(ErrorCode.REMOTE_ERROR);
        }
        if (!result.isSuccess()) {
            throw new BusinessException(result.getCode(), result.getMsg());
        }
        return result.getData();
    }
}