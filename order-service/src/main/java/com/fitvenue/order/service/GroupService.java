package com.fitvenue.order.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fitvenue.api.dto.UserDTO;
import com.fitvenue.api.feign.UserClient;
import com.fitvenue.api.feign.VenueClient;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.util.JsonUtils;
import com.fitvenue.order.dto.CreateOrderDTO;
import com.fitvenue.order.entity.BookingGroup;
import com.fitvenue.order.entity.GroupMember;
import com.fitvenue.order.entity.Order;
import com.fitvenue.order.entity.OrderItem;
import com.fitvenue.order.entity.PaymentRecord;
import com.fitvenue.order.mapper.BookingGroupMapper;
import com.fitvenue.order.mapper.GroupMemberMapper;
import com.fitvenue.order.mapper.OrderItemMapper;
import com.fitvenue.order.mapper.OrderMapper;
import com.fitvenue.order.mapper.PaymentRecordMapper;
import com.fitvenue.order.vo.GroupVO;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fitvenue.common.constant.MqConstants;
import com.fitvenue.common.msg.GroupDelayCloseMsg;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 拼场服务：发起成团、加入、支付推进、超时失败退款。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroupService {

    /**
     * 团成员状态：已支付
     */
    public static final int MEMBER_PAID = 1;
    /**
     * 团成员状态：已退款
     */
    public static final int MEMBER_REFUNDED = 2;

    private final BookingGroupMapper groupMapper;
    private final GroupMemberMapper groupMemberMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final CouponService couponService;
    private final VenueClient venueClient;
    private final UserClient userClient;
    private final RocketMQTemplate rocketMQTemplate;

    /**
     * 成员订单支付超时（分钟），与 OrderService 共用同一配置项
     */
    @Value("${fitvenue.order.pay-timeout-minutes:15}")
    private int payTimeoutMinutes;

    /**
     * 下单成功后创建拼场团
     */
    public void createGroupForOrder(Order order, CreateOrderDTO dto) {
        // 双重校验：OrderService 已校验过一次，此处防御其他调用路径传入非法人数
        if (dto.getNeedNum() == null || dto.getNeedNum() < 2 || dto.getNeedNum() > 20) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "成团人数须在 2-20 人之间");
        }
        LocalDateTime now = LocalDateTime.now();
        // 招募截止：开场前 2 小时，且不超过创建后 24 小时；最少保底 10 分钟
        LocalDateTime startDateTime = order.getSlotDate().atTime(order.getStartTime());
        LocalDateTime expireAt = startDateTime.minusHours(2);
        if (expireAt.isAfter(now.plusHours(24))) {
            expireAt = now.plusHours(24);
        }
        if (expireAt.isBefore(now.plusMinutes(10))) {
            expireAt = now.plusMinutes(10);
        }
        BookingGroup group = new BookingGroup();
        group.setInitiatorId(order.getUserId());
        group.setVenueId(order.getVenueId());
        group.setVenueName(order.getVenueName());
        // 场地取订单明细第一个时段所属场地
        List<OrderItem> relatedItems = orderItemMapper.selectList(
                new LambdaQueryWrapper<OrderItem>()
                        .eq(OrderItem::getOrderNo, order.getOrderNo())
                        .orderByAsc(OrderItem::getStartTime));
        group.setCourtId(relatedItems.isEmpty() ? null : relatedItems.get(0).getCourtId());
        group.setSlotDate(order.getSlotDate());
        group.setStartTime(order.getStartTime());
        group.setEndTime(order.getEndTime());
        group.setTitle(dto.getTitle());
        group.setNote(dto.getNote());
        group.setNeedNum(dto.getNeedNum());
        // joined_num 是"已支付人数"，发起人支付后才计 1；创建时为 0
        group.setJoinedNum(0);
        group.setExpireAt(expireAt);
        group.setStatus(BookingGroup.STATUS_FORMING);
        group.setRelatedOrderNo(order.getOrderNo());
        groupMapper.insert(group);
        // 回填订单的 group_id：团主订单与团双向关联
        order.setGroupId(group.getId());
        orderMapper.updateById(order);
        // 到期延迟消息：与 GroupExpireJob 双保险（发送失败仅记录日志，不触发全局事务回滚）
        long delayMs = Math.max(1000, Duration.between(LocalDateTime.now(), expireAt).toMillis());
        Runnable sendDelay = () -> {
            try {
                rocketMQTemplate.syncSendDelayTimeMills(MqConstants.TOPIC_GROUP_DELAY_CLOSE,
                        new GroupDelayCloseMsg(String.valueOf(group.getId())), delayMs);
            } catch (Exception e) {
                log.error("拼场到期延迟消息发送失败（groupExpireJob 将兜底）groupNo={}", group.getId(), e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendDelay.run();
                }
            });
        } else {
            sendDelay.run();
        }
        log.info("拼场团创建成功 groupNo={} orderNo={} needNum={} expireAt={}",
                group.getId(), order.getOrderNo(), dto.getNeedNum(), expireAt);
    }

    /**
     * 按团号查团：团号即雪花 ID 字符串，非数字直接按"团不存在"处理（防非法路径参数打穿）
     */
    public BookingGroup getByNo(String groupNo) {
        Long id;
        try {
            id = Long.valueOf(groupNo);
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.GROUP_NOT_FOUND);
        }
        BookingGroup group = groupMapper.selectById(id);
        if (group == null) {
            throw new BusinessException(ErrorCode.GROUP_NOT_FOUND);
        }
        return group;
    }

    /**
     * 拼场大厅：招募中、未满员、未过期
     */
    public List<GroupVO> ongoing() {
        List<BookingGroup> groups = groupMapper.selectList(
                new LambdaQueryWrapper<BookingGroup>()
                        .eq(BookingGroup::getStatus, BookingGroup.STATUS_FORMING)
                        .gt(BookingGroup::getExpireAt, LocalDateTime.now())
                        .apply("joined_num < need_num")
                        .orderByDesc(BookingGroup::getId)
                        .last("limit 20"));
        return groups.stream().map(g -> toVO(g, false)).collect(Collectors.toList());
    }

    /**
     * 拼场详情（公开页）：带成员列表
     */
    public GroupVO detail(String groupNo) {
        return toVO(getByNo(groupNo), true);
    }

    /** 判断用户是否已成为该拼场团成员 */
    public boolean isMember(Long groupId, Long userId) {
        Long count = groupMemberMapper.selectCount(new LambdaQueryWrapper<GroupMember>()
                .eq(GroupMember::getGroupId, groupId)
                .eq(GroupMember::getUserId, userId));
        return count != null && count > 0;
    }

    /**
     * 加入拼场：创建成员待支付订单（事务内锁券+落单，防插单失败导致券永久锁定）
     */
    @Transactional(rollbackFor = Exception.class)
    public Order createMemberOrder(BookingGroup group, Long userId, Long couponId) {
        // 校验发起人已支付，避免"团主未付但成员先成团"的边界
        Order related = orderByNo(group.getRelatedOrderNo());
        if (related.getStatus() != Order.STATUS_PAID) {
            throw new BusinessException(ErrorCode.GROUP_STATUS_ERROR, "发起人尚未完成支付，暂不能加入");
        }
        // 信用分风控：低信用用户禁止参与拼场（与发起侧同一条 60 分红线）
        UserDTO user = JsonUtils.getData(userClient.getUser(userId));
        if (user == null || user.getCreditScore() == null || user.getCreditScore() < 60) {
            throw new BusinessException(ErrorCode.CREDIT_TOO_LOW);
        }

        long needNum = group.getNeedNum();
        long share = related.getTotalAmountCents() / needNum;
        // 券门槛按成员份额判断：一张券只抵扣本人份额，不影响他人
        long discount = 0;
        if(couponId != null) {
            discount = couponService.freezeCoupon(couponId, userId, share);
        }

        Order order = new Order();
        order.setOrderNo("FV" + IdWorker.getIdStr());
        order.setUserId(userId);
        order.setVenueId(group.getVenueId());
        order.setVenueName(group.getVenueName());
        order.setType(Order.TYPE_GROUP);
        order.setGroupId(group.getId());
        order.setStatus(Order.STATUS_UNPAID);
        // total 记整包总价（口径与团主单一致），实付只付本人份额
        order.setTotalAmountCents(related.getTotalAmountCents());
        order.setDiscountAmountCents(discount);
        order.setPayAmountCents(Math.max(0, share - discount));
        order.setCouponId(couponId);
        order.setSlotCount(related.getSlotCount());
        order.setSlotDate(group.getSlotDate());
        order.setStartTime(group.getStartTime());
        order.setEndTime(group.getEndTime());
        order.setPayTimeoutAt(LocalDateTime.now().plusMinutes(payTimeoutMinutes));
        orderMapper.insert(order);
        log.info("拼场成员订单创建 groupNo={} orderNo={} userId={} share={}",
                group.getId(), order.getOrderNo(), userId, share);
        return order;
    }

    /**
     * 成员支付成功后推进成团进度
     */
    @Transactional(rollbackFor = Exception.class)
    public void onMemberPaid(Order order) {
        BookingGroup group = groupMapper.selectById(order.getGroupId());
        if (group == null) {
            throw new BusinessException(ErrorCode.GROUP_NOT_FOUND);
        }
        // 发起人必须已支付才能计入进度（发起人自己首次支付时 related 必然已是 PAID）
        Order related = orderByNo(group.getRelatedOrderNo());
        if (related.getStatus() != Order.STATUS_PAID) {
            throw new BusinessException(ErrorCode.GROUP_STATUS_ERROR, "发起人尚未支付，无法计入成团进度");
        }

        GroupMember member = new GroupMember();
        member.setGroupId(group.getId());
        member.setUserId(order.getUserId());
        member.setOrderNo(order.getOrderNo());
        member.setStatus(MEMBER_PAID);
        member.setJoinedAt(LocalDateTime.now());
        try {
            groupMemberMapper.insert(member);
        } catch (DuplicateKeyException e) {
            // 唯一键(group_id, user_id)兜底：同一用户重复加入
            throw new BusinessException(ErrorCode.GROUP_STATUS_ERROR, "请勿重复加入该团");
        }

        // CAS 增加已支付人数：招募中 且 未满员 才允许 +1
        int rows = groupMapper.update(null, new LambdaUpdateWrapper<BookingGroup>()
                .eq(BookingGroup::getId, group.getId())
                .eq(BookingGroup::getStatus, BookingGroup.STATUS_FORMING)
                .apply("joined_num < need_num")
                .setSql("joined_num = joined_num + 1")
                .set(BookingGroup::getUpdatedAt, LocalDateTime.now()));
        if (rows == 0) {
            throw new BusinessException(ErrorCode.GROUP_FULL);
        }

        // 重新读取（本事务内可见自己的 +1）判断是否满员
        BookingGroup fresh = groupMapper.selectById(group.getId());
        if (fresh.getJoinedNum() >= fresh.getNeedNum()) {
            // 成团：CAS 0→1 抢占成团权，防并发双 confirm
            int rows2 = groupMapper.update(null, new LambdaUpdateWrapper<BookingGroup>()
                    .eq(BookingGroup::getId, group.getId())
                    .eq(BookingGroup::getStatus, BookingGroup.STATUS_FORMING)
                    .set(BookingGroup::getStatus, BookingGroup.STATUS_SUCCESS)
                    .set(BookingGroup::getUpdatedAt, LocalDateTime.now()));
            if (rows2 > 0) {
                // 团主订单的 lock_order_no 覆盖整包时段，按它一次性 锁定→已约
                JsonUtils.getData(venueClient.confirmSlots(group.getRelatedOrderNo()));
                log.info("拼场成团成功 groupNo={} needNum={}", group.getId(), fresh.getNeedNum());
            }
        }
    }

    /**
     * 拼场失败：CAS 0→2 后释放时段 + 全额退款（已支付成员与发起人）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void failGroup(BookingGroup group, String cause) {
        // CAS 抢占失败处理权：第二个并发触发者 here rows=0 直接返回，退款逻辑只会跑一次
        int rows = groupMapper.update(null, new LambdaUpdateWrapper<BookingGroup>()
                .eq(BookingGroup::getId, group.getId())
                .eq(BookingGroup::getStatus, BookingGroup.STATUS_FORMING)
                .set(BookingGroup::getStatus, BookingGroup.STATUS_FAILED)
                .set(BookingGroup::getUpdatedAt, LocalDateTime.now()));
        if (rows == 0) {
            return;
        }
        log.info("拼场失败 groupNo={} cause={}", group.getId(), cause);
        try {
            // 释放整包时段（团主单的 lock_order_no），失败由 venue 的 SlotReconcileJob 兜底
            JsonUtils.getData(venueClient.releaseSlots(group.getRelatedOrderNo()));
        } catch (Exception e) {
            log.error("拼场失败释放时段异常，待对账任务兜底 groupNo={}", group.getId(), e);
        }

        // 发起人订单退款（状态 2已支付→5已退款 + 退款流水）
        String relatedOrderNo = group.getRelatedOrderNo();
        refundOrder(relatedOrderNo);
        // 成员退款（跳过已退过的发起人订单号，减少冗余查询）
        List<GroupMember> members = groupMemberMapper.selectList(
                new LambdaQueryWrapper<GroupMember>()
                        .eq(GroupMember::getGroupId, group.getId()));
        for (GroupMember member : members) {
            if (!member.getOrderNo().equals(relatedOrderNo)) {
                refundOrder(member.getOrderNo());
            }
            groupMemberMapper.update(null, new LambdaUpdateWrapper<GroupMember>()
                    .eq(GroupMember::getId, member.getId())
                    .set(GroupMember::getStatus, MEMBER_REFUNDED));
        }

        // 未支付成员订单直接取消
        cancelUnpaidMemberOrders(group.getId());
    }

    /**
     * 发起人超时未支付 → 团取消（0→3），释放时段，取消未支付成员订单。
     */
    @Transactional(rollbackFor = Exception.class)
    public void cancelGroupWhenInitiatorTimeout(String relatedOrderNo) {
        BookingGroup group = groupMapper.selectOne(new LambdaQueryWrapper<BookingGroup>()
                .eq(BookingGroup::getRelatedOrderNo, relatedOrderNo));
        if (group == null) {
            return;
        }
        // CAS 0→3：已是成团/失败/取消则不再处理（幂等出口）
        int rows = groupMapper.update(null,
                new LambdaUpdateWrapper<BookingGroup>()
                        .eq(BookingGroup::getId, group.getId())
                        .eq(BookingGroup::getStatus, BookingGroup.STATUS_FORMING)
                        .set(BookingGroup::getStatus, BookingGroup.STATUS_CANCELLED)
                        .set(BookingGroup::getUpdatedAt, LocalDateTime.now()));
        if (rows == 0) {
            return;
        }
        log.info("发起人超时未支付，拼场团取消 groupNo={}", group.getId());
        try {
            JsonUtils.getData(venueClient.releaseSlots(group.getRelatedOrderNo()));
        } catch (Exception e) {
            log.error("团取消释放时段异常，待对账任务兜底 groupNo={}", group.getId(), e);
        }
        cancelUnpaidMemberOrders(group.getId());
    }

    /**
     * 单笔订单退款：CAS 2已支付→5已退款 保证只退一次
     */
    private void refundOrder(String orderNo) {
        Order order = orderByNo(orderNo);
        if(order.getStatus() != Order.STATUS_PAID) {
            return;
        }
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, orderNo)
                .eq(Order::getStatus, Order.STATUS_PAID)
                .set(Order::getStatus, Order.STATUS_REFUNDED)
                .set(Order::getUpdatedAt, LocalDateTime.now()));
        if (rows == 0) {
            return;
        }
        PaymentRecord refund = new PaymentRecord();
        refund.setPaymentNo("R" + IdWorker.getIdStr());
        refund.setOrderNo(orderNo);
        refund.setUserId(order.getUserId());
        // 全额退实付金额
        refund.setAmountCents(order.getPayAmountCents());
        refund.setType(PaymentRecord.TYPE_REFUND);
        refund.setStatus(1);
        refund.setChannel("MOCK");
        paymentRecordMapper.insert(refund);
        log.info("拼场失败退款完成 orderNo={} amount={}", orderNo, order.getPayAmountCents());
    }

    /**
     * 取消团内全部待支付成员订单
     */
    private void cancelUnpaidMemberOrders(Long groupId) {
        // 先查出待取消订单
        List<Order> toCancel = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getGroupId, groupId)
                .eq(Order::getStatus, Order.STATUS_UNPAID));
        for(Order order : toCancel) {
            int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                    .eq(Order::getOrderNo, order.getOrderNo())
                    .eq(Order::getStatus, Order.STATUS_UNPAID)
                    .set(Order::getStatus, Order.STATUS_CANCELLED)
                    .set(Order::getUpdatedAt, LocalDateTime.now()));
            if(rows > 0) {
                // 只有真正取消成功的订单才退券，防止与成员自身关单链路并发时重复处理
                couponService.returnCoupon(order.getCouponId());
            }
        }
    }

    /**
     * 按订单号查订单，不存在抛 ORDER_NOT_FOUND
     */
    public Order orderByNo(String orderNo) {
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNo, orderNo));
        if(order == null) {
            throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        }
        return order;
    }

    /**
     * BookingGroup → GroupVO 转换；withMembers=true 时批量拉取成员用户信息
     */
    public GroupVO toVO(BookingGroup group, boolean withMembers) {
        GroupVO vo = new GroupVO();
        vo.setGroupNo(String.valueOf(group.getId()));
        vo.setInitiatorId(group.getInitiatorId());
        vo.setVenueId(group.getVenueId());
        vo.setVenueName(group.getVenueName());
        vo.setCourtId(group.getCourtId());
        vo.setSlotDate(group.getSlotDate());
        vo.setStartTime(group.getStartTime());
        vo.setEndTime(group.getEndTime());
        vo.setTitle(group.getTitle());
        vo.setNote(group.getNote());
        vo.setNeedNum(group.getNeedNum());
        vo.setJoinedNum(group.getJoinedNum());
        vo.setExpireAt(group.getExpireAt());
        vo.setStatus(group.getStatus());
        vo.setCreatedAt(group.getCreatedAt());
        if(withMembers) {
            List<GroupMember> members = groupMemberMapper.selectList(new LambdaQueryWrapper<GroupMember>()
                    .eq(GroupMember::getGroupId, group.getId())
                    .orderByAsc(GroupMember::getId));
            List<Long> userIds =members.stream().map(GroupMember::getUserId).toList();
            Map<Long, UserDTO> users = userIds.isEmpty() ? Map.of() : JsonUtils.getData(userClient.batchGet(userIds));
            vo.setMembers(members.stream().map(m -> {
                GroupVO.MemberVO mv = new GroupVO.MemberVO();
                UserDTO u = users.get(m.getUserId());
                mv.setNickname(u == null ? "神秘球友" : mask(u.getNickname()));
                mv.setStatus(m.getStatus());
                mv.setJoinedAt(m.getJoinedAt());
                return mv;
            }).collect(Collectors.toList()));
        }
        return vo;
    }

    /**
     * 昵称脱敏：保留首字符
     */
    private String mask(String nickname) {
        if (nickname == null || nickname.isEmpty()) {
            return "球友";
        }
        int cp = nickname.codePointAt(0);
        return new String(Character.toChars(cp)) + "**";
    }
}












