package com.fitvenue.venue.job;

import com.fitvenue.venue.service.SearchService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * ES 全量同步兜底任务（每天凌晨 3 点）：增量同步失败的数据由本任务全量重建修复
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EsSyncJob {

    private final SearchService searchService;

    /**
     * 全量重建入口（xxl-job 每天凌晨 3 点调度）。
     * 增量同步（saveDoc）失败只留 warn 日志，数据差异由本任务以"删索引重建"方式最终修复，
     * 最终一致性由调度周期保证；重建内部已整体 try/catch，异常不会外抛打断调度器。
     */
    @XxlJob("esSyncJob")
    public void esSyncJob() {
        log.info("esSyncJob 开始全量重建 ES 索引");
        searchService.rebuildAll();
        XxlJobHelper.log("esSyncJob 全量重建执行完成");
    }
}