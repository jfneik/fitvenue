package com.fitvenue.common.exception;

import com.fitvenue.common.result.ErrorCode;
import lombok.Getter;

/**
 * 业务异常：Service 层统一抛出，由 GlobalExceptionHandler 兜底转换为 Result。
 * 继承 RuntimeException 以免层层声明 throws 污染方法签名；
 * 携带 int 错误码，使跨服务 Feign 解包时错误码可原样透传给前端（见 JsonUtils.getData）。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final int code;

    /**
     * 最常用构造：直接用全局错误码枚举，msg 取枚举默认文案（如 SLOT_CONFLICT 的"手慢了"）
     */
    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMsg());
        this.code = errorCode.getCode();
    }

    /**
     * 用错误码枚举 + 自定义文案：错误码语义不变但需要补充上下文时使用
     * （如 REMOTE_ERROR 配"用户服务暂不可用"）
     */
    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }

    /**
     * 纯数值错误码构造：用于透传远程服务返回的 code（枚举里没有对应项时），
     * 保证错误码跨服务不丢失
     */
    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }
}