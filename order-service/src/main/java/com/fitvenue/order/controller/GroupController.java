package com.fitvenue.order.controller;

import com.fitvenue.common.result.Result;
import com.fitvenue.order.service.GroupService;
import com.fitvenue.order.vo.GroupVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 拼场接口：大厅与详情（公开浏览）
 */
@RestController
@RequestMapping("/api/group")
@RequiredArgsConstructor
public class GroupController {

    private final GroupService groupService;

    /**
     * 拼场大厅：当前招募中、未满员、未过期的团（公开接口，最多返回 20 条）
     */
    @GetMapping("/ongoing")
    public Result<List<GroupVO>> ongoing() {
        return Result.ok(groupService.ongoing());
    }

    /**
     * 拼场详情：含成员列表（昵称脱敏），公开访问
     */
    @GetMapping("/{groupNo}")
    public Result<GroupVO> detail(@PathVariable String groupNo) {
        return Result.ok(groupService.detail(groupNo));
    }
}