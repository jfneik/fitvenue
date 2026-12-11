package com.fitvenue.venue.service;

import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import com.fitvenue.common.result.PageResult;
import com.fitvenue.venue.entity.Venue;
import com.fitvenue.venue.es.VenueDoc;
import com.fitvenue.venue.mapper.VenueMapper;
import com.fitvenue.venue.repository.VenueEsRepository;
import com.fitvenue.venue.vo.VenueVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.query.highlight.Highlight;
import org.springframework.data.elasticsearch.core.query.highlight.HighlightField;
import org.springframework.data.elasticsearch.core.query.highlight.HighlightParameters;
import org.springframework.data.elasticsearch.core.query.HighlightQuery;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ES 搜索服务：场馆全文检索（multiMatch + 过滤 + 名称高亮）、增量同步、全量重建。
 * 降级策略：所有 ES 调用整体 try/catch——搜索失败返回空 PageResult（搜索降级不影响主流程）；
 * 同步失败仅 log.warn，由 esSyncJob 全量重建兜底。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SearchService {

    private final ElasticsearchOperations elasticsearchOperations;
    private final VenueEsRepository venueEsRepository;
    private final VenueMapper venueMapper;

    /**
     * 场馆搜索：keyword 为空时仅按过滤条件检索；
     * multiMatch 覆盖 name^3/intro/address（名称权重最高）；city/tags/status 为 term 过滤（仅上架）；
     * name 字段 <em> 高亮；分页返回。
     */
    private static final int MAX_RESULT_WINDOW = 10_000;

    public PageResult<VenueVO> search(String keyword, String city, String tag, long current, long size) {
        long safeCurrent = Math.max(current, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);
        if ((safeCurrent - 1) * safeSize >= MAX_RESULT_WINDOW) {
            return PageResult.of(Collections.emptyList(), 0L, safeCurrent, safeSize);
        }
        try {
            NativeQuery query = NativeQuery.builder()
                    .withQuery(q -> q.bool((BoolQuery.Builder b) -> {
                        if (StringUtils.hasText(keyword)) {
                            b.must(m -> m.multiMatch(mm -> mm
                                    .query(keyword)
                                    .fields("name^3", "intro", "address")));
                        }
                        if (StringUtils.hasText(city)) {
                            b.filter(f -> f.term(t -> t.field("city").value(city)));
                        }
                        if (StringUtils.hasText(tag)) {
                            b.filter(f -> f.term(t -> t.field("tags").value(tag)));
                        }
                        // 只返回上架场馆
                        b.filter(f -> f.term(t -> t.field("status").value(1)));
                        return b;
                    }))
                    .withHighlightQuery(new HighlightQuery(
                            new Highlight(HighlightParameters.builder()
                                            .withPreTags("<em>")
                                            .withPostTags("</em>")
                                            .build(),
                                    List.of(new HighlightField("name"))),
                            VenueDoc.class))
                    .withPageable(PageRequest.of((int) (safeCurrent - 1), (int) safeSize))
                    .build();
            SearchHits<VenueDoc> hits = elasticsearchOperations.search(query, VenueDoc.class);
            List<VenueVO> list = new ArrayList<>();
            for (SearchHit<VenueDoc> hit : hits.getSearchHits()) {
                VenueVO vo = toVO(hit.getContent());
                // 用高亮片段替换名称，前端渲染 <em> 标签
                List<String> highlight = hit.getHighlightField("name");
                if (!highlight.isEmpty()) {
                    vo.setName(highlight.get(0));
                }
                list.add(vo);
            }
            return PageResult.of(list, hits.getTotalHits(), safeCurrent, safeSize);
        } catch (Exception e) {
            // 搜索降级：ES 不可用不影响主流程
            log.error("ES 场馆搜索失败，降级返回空结果 keyword={}", keyword, e);
            return PageResult.of(Collections.emptyList(), 0L, safeCurrent, safeSize);
        }
    }

    /**
     * 增量同步单条场馆文档（admin 增/改/上下架后调用），失败仅告警
     */
    public void saveDoc(Venue venue) {
        try {
            elasticsearchOperations.save(VenueDoc.from(venue));
        } catch (Exception e) {
            log.warn("ES 同步场馆文档失败 venueId={}", venue.getId(), e);
        }
    }

    /**
     * 删除场馆文档（预留：场馆无删除接口，全量重建时索引整体重建）
     */
    public void deleteDoc(Long venueId) {
        try {
            venueEsRepository.deleteById(String.valueOf(venueId));
        } catch (Exception e) {
            log.warn("ES 删除场馆文档失败 venueId={}", venueId, e);
        }
    }

    /**
     * 全量重建：删索引 → 按实体映射重建 → 全量写入（esSyncJob 兜底任务调用）
     */
    public void rebuildAll() {
        try {
            IndexOperations indexOps = elasticsearchOperations.indexOps(VenueDoc.class);
            if (indexOps.exists()) {
                indexOps.delete();
            }
            indexOps.createWithMapping();
            List<VenueDoc> docs = venueMapper.selectList(null).stream().map(VenueDoc::from).toList();
            if (!docs.isEmpty()) {
                venueEsRepository.saveAll(docs);
            }
            log.info("ES 全量重建完成，共 {} 个场馆", docs.size());
        } catch (Exception e) {
            log.error("ES 全量重建失败", e);
        }
    }

    /**
     * ES 文档 → VO：名称可能已被高亮片段（<em> 标签）在上层替换后覆盖；
     * 均分从 Double 回转 BigDecimal 并保留 1 位小数，与 DB 展示口径一致。
     * 注意：详情类字段（district/lng/lat 等）索引未存，搜索列表不返回，详情走缓存接口
     */
    private VenueVO toVO(VenueDoc doc) {
        VenueVO vo = new VenueVO();
        vo.setId(doc.getId() == null ? null : Long.valueOf(doc.getId()));
        vo.setName(doc.getName());
        vo.setCity(doc.getCity());
        vo.setAddress(doc.getAddress());
        vo.setCover(doc.getCover());
        vo.setIntro(doc.getIntro());
        vo.setTags(doc.getTags());
        vo.setBasePriceCents(doc.getBasePriceCents());
        vo.setStatus(doc.getStatus());
        if (doc.getAvgScore() != null) {
            vo.setAvgScore(java.math.BigDecimal.valueOf(doc.getAvgScore()).setScale(1, java.math.RoundingMode.HALF_UP));
        }
        return vo;
    }
}