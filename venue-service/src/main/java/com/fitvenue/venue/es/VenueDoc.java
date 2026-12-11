package com.fitvenue.venue.es;

import com.fitvenue.venue.entity.Venue;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

import java.io.Serializable;
import java.util.List;

/**
 * 场馆 ES 文档（索引 fitvenue_venue）：搜索宽表。
 * 索引由 esSyncJob 全量重建统一管理（createIndex=false），增量同步走 admin 增/改/上下架后的 saveDoc。
 */
@Data
@Document(indexName = "fitvenue_venue", createIndex = false)
public class VenueDoc implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 场馆 id（字符串化） */
    @Id
    private String id;

    /** 场馆名称（Text，multiMatch 权重最高，支持 <em> 高亮） */
    @Field(type = FieldType.Text)
    private String name;

    /** 简介（Text，multiMatch 低权重命中） */
    @Field(type = FieldType.Text)
    private String intro;

    /** 详细地址（Text，可被关键词命中） */
    @Field(type = FieldType.Text)
    private String address;

    /** 城市精确过滤 */
    @Field(type = FieldType.Keyword)
    private String city;

    /** 标签精确过滤 */
    @Field(type = FieldType.Keyword)
    private List<String> tags;

    /** 平均评分（数值排序/展示用） */
    @Field(type = FieldType.Double)
    private Double avgScore;

    /** 0下架 1上架（搜索仅返回上架） */
    @Field(type = FieldType.Integer)
    private Integer status;

    /** 封面图 URL（Keyword，直出展示不参与检索） */
    @Field(type = FieldType.Keyword)
    private String cover;

    /** 每小时基础价（分） */
    @Field(type = FieldType.Long)
    private Long basePriceCents;

    /**
     * 实体 → 搜索文档：tags 逗号分隔串拆为 Keyword 数组（term 过滤用），
     * 均分转 Double（ES 数值类型）；id 字符串化以匹配 ES 文档 _id
     */
    public static VenueDoc from(Venue venue) {
        VenueDoc doc = new VenueDoc();
        doc.setId(String.valueOf(venue.getId()));
        doc.setName(venue.getName());
        doc.setIntro(venue.getIntro());
        doc.setAddress(venue.getAddress());
        doc.setCity(venue.getCity());
        doc.setTags(venue.getTags() == null || venue.getTags().isBlank()
                ? List.of()
                : java.util.Arrays.stream(venue.getTags().split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList());
        doc.setAvgScore(venue.getAvgScore() == null ? null : venue.getAvgScore().doubleValue());
        doc.setStatus(venue.getStatus());
        doc.setCover(venue.getCover());
        doc.setBasePriceCents(venue.getBasePriceCents());
        return doc;
    }
}