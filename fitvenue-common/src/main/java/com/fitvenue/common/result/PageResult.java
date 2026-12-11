package com.fitvenue.common.result;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 统一分页响应：与 MyBatis-Plus 的 IPage 解耦的纯 VO 结构，
 * 前端只依赖这四个字段（list/total/current/size），底层分页实现可替换。
 */
@Data
public class PageResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 当前页数据列表，无数据时为空列表而非 null
     */
    private List<T> list;
    /**
     * 满足条件的总记录数（用于前端计算总页数）
     */
    private Long total;
    /**
     * 当前页码，从 1 开始
     */
    private Long current;
    /**
     * 每页条数
     */
    private Long size;

    /**
     * 从 MP 分页结果或手工组装的参数构建分页响应；
     * 用 Long 承载 current/size 以兼容前端 JSON 数值类型
     */
    public static <T> PageResult<T> of(List<T> list, Long total, Long current, Long size) {
        PageResult<T> page = new PageResult<>();
        page.setList(list);
        page.setTotal(total);
        page.setCurrent(current);
        page.setSize(size);
        return page;
    }
}