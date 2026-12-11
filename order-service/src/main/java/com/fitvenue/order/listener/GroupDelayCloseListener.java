package com.fitvenue.order.listener;

import com.fitvenue.common.constant.MqConstants;
import com.fitvenue.common.msg.GroupDelayCloseMsg;
import com.fitvenue.order.entity.BookingGroup;
import com.fitvenue.order.mapper.BookingGroupMapper;
import com.fitvenue.order.service.GroupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

/**
 * 拼场团到期消费者：与 GroupExpireJob 双保险
 */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = MqConstants.TOPIC_GROUP_DELAY_CLOSE, consumerGroup = "fitvenue-order-group-delay-group")
public class GroupDelayCloseListener implements RocketMQListener<GroupDelayCloseMsg> {

    private final BookingGroupMapper groupMapper;
    private final GroupService groupService;

    /**
     * 消息入口：团不存在或已非招募中直接确认消费（幂等出口），否则走失败退款补偿链
     */
    @Override
    public void onMessage(GroupDelayCloseMsg msg) {
        if (msg == null || msg.getGroupNo() == null || msg.getGroupNo().isBlank()) {
            log.warn("忽略空拼场到期消息");
            return;
        }
        Long groupId;
        try {
            groupId = Long.valueOf(msg.getGroupNo());
        } catch (NumberFormatException e) {
            log.warn("忽略非法拼场到期消息 groupNo={}", msg.getGroupNo());
            return;
        }
        log.info("收到拼场到期消息 groupNo={}", groupId);
        BookingGroup group = groupMapper.selectById(groupId);
        if (group == null || !Integer.valueOf(BookingGroup.STATUS_FORMING).equals(group.getStatus())) {
            return;
        }
        groupService.failGroup(group, "招募到期（MQ 延迟消息）");
    }
}
