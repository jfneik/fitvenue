package com.fitvenue.user.controller;

import com.fitvenue.api.dto.AdjustCreditDTO;
import com.fitvenue.api.dto.UserDTO;
import com.fitvenue.common.result.Result;
import com.fitvenue.user.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 内部接口：仅供其他服务通过 Feign 调用（网关已隔离外部访问，过滤器校验 X-Inner-Token）
 */
@RestController
@RequestMapping("/inner/user")
@RequiredArgsConstructor
public class InnerUserController {

    private final UserService userService;

    /**
     * 单用户查询（order-service 拼场信用分校验、venue-service 评价展示等场景）
     */
    @GetMapping("/{id}")
    public Result<UserDTO> getUser(@PathVariable("id") Long id) {
        return Result.ok(userService.getDTO(id));
    }

    /**
     * 批量用户查询：返回 Map<userId, UserDTO>，缺失 key 表示用户不存在
     */
    @PostMapping("/batch")
    public Result<Map<Long, UserDTO>> batchGet(@RequestBody List<Long> ids) {
        return Result.ok(userService.batchGetDTO(ids));
    }

    /**
     * 信用分增减（0-200 钳制，单次幅度<=100）：核销 +1、拼场违约扣分等场景，reason 落日志留痕
     */
    @PostMapping("/credit/adjust")
    public Result<Void> adjustCredit(@Valid @RequestBody AdjustCreditDTO dto) {
        userService.adjustCredit(dto.getUserId(), dto.getDelta(), dto.getReason());
        return Result.ok();
    }
}