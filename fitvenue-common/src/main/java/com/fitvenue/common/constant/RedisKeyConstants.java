package com.fitvenue.common.constant;

/**
 * Redis Key 规划（全项目唯一出处，禁止散落魔法字符串）
 */
public final class RedisKeyConstants {

    private RedisKeyConstants() {
    }

    /** 时段状态位："1"可约 "2"锁定 "3"已约 */
    public static final String SLOT_STATUS = "slot:status:%d";
    /** 时段日历缓存 */
    public static final String SLOT_CALENDAR = "slot:calendar:%d:%s";
    /** 场馆详情缓存 */
    public static final String VENUE_INFO = "venue:info:%d";
    /** 场馆空值缓存（防穿透） */
    public static final String VENUE_NULL = "venue:null:%d";
    /** 场馆 GEO 集合 */
    public static final String VENUE_GEO = "venue:geo";
    /** 周热门场馆 ZSet */
    public static final String VENUE_HOT_WEEK = "venue:hot:week";
    /** 登录验证码 */
    public static final String USER_CODE = "user:code:%s";
    /** 下单幂等键 */
    public static final String ORDER_IDEMPOTENT = "idempotent:order:%s";
    /** 用户下单互斥锁 */
    public static final String ORDER_USER_LOCK = "order:lock:%d";
    /** 订单互斥锁（支付/取消/关单） */
    public static final String ORDER_NO_LOCK = "order:lock:no:%s";
    /** 优惠券库存 */
    public static final String COUPON_STOCK = "coupon:stock:%d";
    /** 领券去重 */
    public static final String COUPON_USER = "coupon:user:%d:%d";
    /** 运动打卡 BitMap */
    public static final String CHECKIN_BITMAP = "checkin:%d:%s";
    /** 核销码（code → orderNo，TTL 5 分钟） */
    public static final String CHECKIN_CODE = "checkin:code:%s";
    /** 核销码反向索引（orderNo → 当前有效 code，用于重新生成时作废旧码） */
    public static final String CHECKIN_CODE_OF_ORDER = "checkin:order:%s";
    /** 验证码发送频控（60s 内同手机号仅允许一次） */
    public static final String USER_CODE_SEND_LIMIT = "user:code:send:%s";
    /** MQ 消费去重 */
    public static final String MQ_CONSUMED = "mq:consumed:%s:%s";
    /** 场馆详情重建互斥锁 */
    public static final String VENUE_INFO_LOCK = "venue:info:lock:%d";
}