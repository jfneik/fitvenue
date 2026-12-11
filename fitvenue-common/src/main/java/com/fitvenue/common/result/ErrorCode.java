package com.fitvenue.common.result;

import lombok.Getter;

/**
 * 全局错误码。0 为成功；1xxx 用户、2xxx 场馆、3xxx 订单、4xxx 优惠券、5xxx 拼场、6xxx 打卡、7xxx 评价、8xxx 远程调用
 */
@Getter
public enum ErrorCode {

    SUCCESS(0, "成功"),
    PARAM_ERROR(400, "参数错误"),
    UNAUTHORIZED(401, "请先登录"),
    FORBIDDEN(403, "无权限访问"),
    NOT_FOUND(404, "资源不存在"),
    TOO_MANY_REQUESTS(429, "当前人数过多，请稍后重试"),
    SYSTEM_ERROR(500, "系统繁忙，请稍后重试"),

    USER_ALREADY_EXISTS(1001, "用户名已存在"),
    USER_NOT_FOUND(1002, "用户不存在"),
    PASSWORD_ERROR(1003, "用户名或密码错误"),
    CODE_ERROR(1004, "验证码错误或已过期"),
    USER_DISABLED(1005, "账号已被禁用"),

    VENUE_CLOSED(2001, "场馆已下架"),
    SLOT_NOT_FOUND(2002, "所选时段不存在"),
    SLOT_CONFLICT(2003, "手慢了，所选时段刚被抢完"),
    SLOT_EXPIRED(2004, "所选时段已过期"),

    ORDER_NOT_FOUND(3001, "订单不存在"),
    ORDER_STATUS_ERROR(3002, "订单状态不正确"),
    ORDER_DUPLICATE(3003, "请勿重复提交"),
    ORDER_NO_PAY_TIMEOUT(3004, "订单已超时关闭"),

    COUPON_NOT_FOUND(4001, "优惠券不存在"),
    COUPON_USED(4002, "优惠券已使用"),
    COUPON_EXPIRED(4003, "优惠券已过期"),
    COUPON_STOCK_EMPTY(4004, "手慢了，券已抢完"),
    COUPON_THRESHOLD_NOT_MET(4005, "未达到优惠券使用门槛"),
    COUPON_ALREADY_CLAIMED(4006, "已领取过该券"),

    GROUP_NOT_FOUND(5001, "拼场团不存在"),
    GROUP_STATUS_ERROR(5002, "拼场团状态已变更"),
    GROUP_FULL(5003, "该团已满员"),
    GROUP_EXPIRED(5004, "该团已过期"),
    GROUP_JOIN_SELF(5005, "不能加入自己发起的拼场"),
    CREDIT_TOO_LOW(5006, "信用分不足，无法参与拼场"),

    CHECKIN_DUPLICATE(6001, "今日已打卡"),

    REVIEW_NOT_ALLOWED(7001, "只有已完成订单才能评价"),
    REVIEW_DUPLICATED(7002, "该订单已评价"),

    REMOTE_ERROR(8001, "远程服务暂不可用，请稍后重试");

    private final int code;
    private final String msg;

    ErrorCode(int code, String msg) {
        this.code = code;
        this.msg = msg;
    }
}