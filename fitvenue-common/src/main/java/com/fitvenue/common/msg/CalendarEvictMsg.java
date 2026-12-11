package com.fitvenue.common.msg;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 时段日历缓存失效消息（延迟双删的"延迟部分"，topic 见 MqConstants.TOPIC_CALENDAR_EVICT）。
 * venue-service 更新时段后先删一次缓存，再发本消息延迟 1s 删第二次：
 * 消费时旧读请求回填的脏缓存已被清理，保证最终一致。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CalendarEvictMsg implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 需要删除的日历缓存 key 列表：slot:calendar:{courtId}:{yyyy-MM-dd}，一次变更可涉及多个场地/日期 */
    private List<String> calendarKeys;
}