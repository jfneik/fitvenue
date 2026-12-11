package com.fitvenue.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 下单请求：type=1 直订（slotIds 必填）；type=2 发起拼场（slotIds + needNum + title）
 */
@Data
public class CreateOrderDTO {

    /** 订单类型：1直订 2发起拼场（type=2 时 needNum/title 生效） */
    @NotNull(message = "订单类型不能为空")
    private Integer type;

    /** 预约时段 ID 列表（直订与发起拼场都传；发起拼场即整包时段，成团后成员共享） */
    @NotEmpty(message = "请选择预约时段")
    @Size(max = 20, message = "单笔订单最多选择 20 个时段")
    private List<@NotNull(message = "时段ID不能为空") Long> slotIds;

    /** 拼场：成团人数（含发起人），2-20 */
    private Integer needNum;

    /** 拼场：标题 */
    @Size(max = 64, message = "标题最长 64 字")
    private String title;

    /** 拼场：说明 */
    @Size(max = 200, message = "说明最长 200 字")
    private String note;

    /** 使用的用户优惠券ID（t_user_coupon.id），可不传 */
    private Long couponId;

    /** 幂等键：前端生成的 UUID；同一键只受理一次（10min TTL），失败重试需换新键 */
    @NotBlank(message = "requestId 不能为空")
    private String requestId;
}