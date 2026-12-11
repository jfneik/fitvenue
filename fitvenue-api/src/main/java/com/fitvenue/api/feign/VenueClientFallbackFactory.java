package com.fitvenue.api.feign;

import com.fitvenue.api.dto.LockSlotsDTO;
import com.fitvenue.api.dto.SlotDTO;
import com.fitvenue.api.dto.VenueDTO;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 场馆服务降级工厂：锁位/确认/释放是交易关键路径，降级即抛异常（fail-fast）。
 * 若锁位被静默降级，订单会创建成功而时段没锁住，引发超卖——宁可让用户重试也不能让数据不一致；
 * 价格快照查询降级同理，拿不到真实价格就绝不能按猜测价格下单。
 * 用 FallbackFactory 而非 Fallback 类：能拿到 cause 记入日志，保留排查线索。
 */
@Slf4j
@Component
public class VenueClientFallbackFactory implements FallbackFactory<VenueClient> {

    /**
     * 每次降级触发时回调，返回一个"直接抛异常"的匿名实现；
     * cause 通常是超时/熔断/连接拒绝，记 message 即可定位网络类故障。
     */
    @Override
    public VenueClient create(Throwable cause) {
        log.error("venue-service 调用降级: {}", cause == null ? "unknown" : cause.getMessage());
        return new VenueClient() {
            @Override
            public Result<VenueDTO> getVenue(Long id) {
                throw remoteError();
            }

            @Override
            public Result<List<SlotDTO>> listSlots(List<Long> slotIds) {
                throw remoteError();
            }

            @Override
            public Result<Void> lockSlots(LockSlotsDTO dto) {
                throw remoteError();
            }

            @Override
            public Result<Void> confirmSlots(String orderNo) {
                throw remoteError();
            }

            @Override
            public Result<Void> releaseSlots(String orderNo) {
                // 释放失败会导致时段被永久占用，靠 SlotReconcileJob 对账任务最终兜底；
                // 此处仍抛异常并把错误上抛到调用方（如延迟关单消费者），由 MQ 重试消化
                throw remoteError();
            }
        };
    }

    /** 统一构造降级异常：REMOTE_ERROR 码 + 指明哪个服务不可用 */
    private BusinessException remoteError() {
        return new BusinessException(ErrorCode.REMOTE_ERROR, "场馆服务暂不可用，请稍后重试");
    }
}