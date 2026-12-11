package com.fitvenue.order.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 拼场团 VO
 */
@Data
public class GroupVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 对外团号 = 团表雪花 ID 字符串 */
    private String groupNo;
    /** 发起人用户 ID */
    private Long initiatorId;
    /** 场馆 ID */
    private Long venueId;
    /** 场馆名称快照 */
    private String venueName;
    /** 场地 ID */
    private Long courtId;
    /** 预约日期 */
    private LocalDate slotDate;
    /** 首时段开始时间 */
    private LocalTime startTime;
    /** 末时段结束时间 */
    private LocalTime endTime;
    /** 拼场标题 */
    private String title;
    /** 拼场说明 */
    private String note;
    /** 成团所需人数（含发起人） */
    private Integer needNum;
    /** 已支付人数 */
    private Integer joinedNum;
    /** 招募截止时间，超时未成团自动失败退款 */
    private LocalDateTime expireAt;
    /** 0招募中 1已成团 2已失败 3已取消 */
    private Integer status;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 成员列表（仅详情返回，昵称脱敏） */
    private List<MemberVO> members;

    /** 拼场成员条目（不暴露成员真实 userId，防止跨团聚合同一用户/脱敏绕过） */
    @Data
    public static class MemberVO implements Serializable {
        private static final long serialVersionUID = 1L;

        /** 脱敏昵称（保留首字符，如"王**"；用户查询缺失兜底"神秘球友"） */
        private String nickname;
        /** 成员状态：1已支付 2已退款 */
        private Integer status;
        /** 支付成功计入成团进度的时间 */
        private LocalDateTime joinedAt;
    }
}