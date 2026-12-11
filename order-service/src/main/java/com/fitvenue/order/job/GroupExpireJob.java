package com.fitvenue.order.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fitvenue.order.entity.BookingGroup;
import com.fitvenue.order.mapper.BookingGroupMapper;
import com.fitvenue.order.service.GroupService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 拼场到期兜底任务
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GroupExpireJob {

    private final BookingGroupMapper groupMapper;
    private final GroupService groupService;

    /**
     * 每 5 分钟执行：扫描上限 100 个到期团，逐个走失败退款补偿
     */
    @XxlJob("groupExpireJob")
    public void groupExpireJob() {
        List<BookingGroup> expired = groupMapper.selectList(new LambdaQueryWrapper<BookingGroup>()
                .eq(BookingGroup::getStatus, BookingGroup.STATUS_FORMING)
                .lt(BookingGroup::getExpireAt, LocalDateTime.now())
                .last("limit 100"));
        int processed = 0;
        for(BookingGroup group : expired) {
            try {
                groupService.failGroup(group, "招募超时（XXL-Job 兜底）");
                processed++;
            } catch (Exception e) {
                log.error("拼场到期处理失败 groupNo={}", group.getId(), e);
            }
        }
        String msg = "扫描到期团=" + expired.size() + "，处理成功=" + processed;
        log.info("groupExpireJob 执行完成: {}", msg);
        XxlJobHelper.handleSuccess(msg);
    }
}
