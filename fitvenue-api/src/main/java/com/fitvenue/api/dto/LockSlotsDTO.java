package com.fitvenue.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 锁位请求（order-service 下单 → venue-service /inner/slots/lock，Seata 全局事务的分支）。
 * orderNo 是贯穿锁位/确认/释放三个环节的业务关联键：
 * DB 侧写入 t_time_slot.lock_order_no，confirm/release 按它定位要推进或回退的时段。
 */
@Data
public class LockSlotsDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 订单号，锁定后写入 t_time_slot.lock_order_no，确认/释放按它匹配 */
    @NotBlank(message = "订单号不能为空")
    private String orderNo;

    /** 发起下单的用户 ID，锁位日志与风控留痕 */
    @NotNull(message = "用户ID不能为空")
    private Long userId;

    /** 要锁定的时段 ID 列表，至少一个；Lua 脚本要求全部处于可约状态，否则整体失败 */
    @NotEmpty(message = "时段不能为空")
    @Size(max = 20, message = "单笔订单最多锁定 20 个时段")
    private List<@NotNull(message = "时段ID不能为空") Long> slotIds;
}