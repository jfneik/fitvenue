package com.fitvenue.common.msg;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 拼场团到期消息：发起拼场时按 expire_at 发送延迟消息，到点检查团是否仍"招募中"，
 * 未满员则失败退款（与 GroupExpireJob 定时任务互为双保险，防消息丢失导致团永远挂起）。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class GroupDelayCloseMsg implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 拼场团编号（= t_booking_group.id 的字符串形式），消费者据此加锁后做状态 CAS 判断 */
    private String groupNo;
}