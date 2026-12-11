package com.fitvenue.api.feign;

import com.fitvenue.api.dto.AdjustCreditDTO;
import com.fitvenue.api.dto.UserDTO;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 用户服务降级工厂：所有接口统一 fail-fast——直接抛 REMOTE_ERROR 业务异常提示"稍后重试"。
 * 为什么不做静默降级（返回默认值/null）：本客户端服务于核销加分、拼场信用分校验等
 * 一致性敏感链路，静默返回假数据会把错误放大成资金/风控问题；快速失败让用户重试是最安全策略。
 * 用 FallbackFactory 而非 Fallback 类：能拿到触发降级的 cause 记入日志，保留排查线索。
 */
@Slf4j
@Component
public class UserClientFallbackFactory implements FallbackFactory<UserClient> {

    /**
     * 每次降级触发时回调，返回一个"直接抛异常"的匿名实现。
     * cause 通常是超时/熔断/连接拒绝，这里只记 message，不打印整个调用方堆栈污染日志。
     */
    @Override
    public UserClient create(Throwable cause) {
        log.error("user-service 调用降级: {}", cause == null ? "unknown" : cause.getMessage());
        return new UserClient() {
            @Override
            public Result<UserDTO> getUser(Long id) {
                throw remoteError();
            }

            @Override
            public Result<Map<Long, UserDTO>> batchGet(List<Long> ids) {
                throw remoteError();
            }

            @Override
            public Result<Void> adjustCredit(AdjustCreditDTO dto) {
                throw remoteError();
            }
        };
    }

    /** 统一构造降级异常：REMOTE_ERROR 码 + 指明哪个服务不可用，便于用户重试与日志定位 */
    private BusinessException remoteError() {
        return new BusinessException(ErrorCode.REMOTE_ERROR, "用户服务暂不可用，请稍后重试");
    }
}