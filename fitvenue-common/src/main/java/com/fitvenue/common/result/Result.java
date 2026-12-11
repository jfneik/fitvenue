package com.fitvenue.common.result;

import lombok.Data;

import java.io.Serializable;

/**
 * 统一响应结构：code=0 表示成功，非 0 为错误码（见 {@link ErrorCode}）。
 * 全项目 HTTP 响应与 Feign 返回值的唯一外壳——三个字段的契约固定不变：
 * 前端只认 code；Feign 调用方用 JsonUtils.getData 解包（code!=0 抛业务异常）。
 * 只提供静态工厂、构造私有化语义（通过 @Data 保留默认构造供反序列化），
 * 保证成功/失败响应的组装口径统一。
 */
@Data
public class Result<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 业务状态码：0 成功；400/401/403/404/429/500 及分段业务码（1xxx 用户、2xxx 场馆……）
     */
    private int code;
    /**
     * 提示文案，可直接展示给用户
     */
    private String msg;
    /**
     * 业务数据，失败时为 null
     */
    private T data;

    /**
     * 成功且无返回数据（如删除、审核通过等写操作）
     */
    public static <T> Result<T> ok() {
        return build(ErrorCode.SUCCESS.getCode(), ErrorCode.SUCCESS.getMsg(), null);
    }

    /**
     * 成功并携带业务数据，data 允许为 null（语义仍是成功）
     */
    public static <T> Result<T> ok(T data) {
        return build(ErrorCode.SUCCESS.getCode(), ErrorCode.SUCCESS.getMsg(), data);
    }

    /**
     * 失败：使用错误码枚举的默认文案
     */
    public static <T> Result<T> fail(ErrorCode errorCode) {
        return build(errorCode.getCode(), errorCode.getMsg(), null);
    }

    /**
     * 失败：纯数值错误码 + 自定义文案，常用于 Feign 解包时透传远程服务的原始 code
     */
    public static <T> Result<T> fail(int code, String msg) {
        return build(code, msg, null);
    }

    /**
     * 失败：错误码枚举 + 自定义文案（如 PARAM_ERROR 配上具体字段提示）
     */
    public static <T> Result<T> fail(ErrorCode errorCode, String msg) {
        return build(errorCode.getCode(), msg, null);
    }

    /**
     * 统一组装入口，所有工厂方法收口到这里，避免三处 set 逻辑各自漂移
     */
    private static <T> Result<T> build(int code, String msg, T data) {
        Result<T> result = new Result<>();
        result.setCode(code);
        result.setMsg(msg);
        result.setData(data);
        return result;
    }

    /**
     * 是否成功：Feign 解包与前端判断的依据，等价于 code==0
     */
    public boolean isSuccess() {
        return this.code == ErrorCode.SUCCESS.getCode();
    }
}