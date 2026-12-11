package com.fitvenue.api.feign;

import com.fitvenue.api.dto.AdjustCreditDTO;
import com.fitvenue.api.dto.UserDTO;
import com.fitvenue.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.Map;

/**
 * 用户服务 Feign 客户端（Nacos 服务名 fitvenue-user，接口前缀 /inner/user/**）。
 * 约定：所有方法返回 Result 外壳，调用方必须用 JsonUtils.getData 解包——
 * 业务失败抛 BusinessException 透传错误码，服务不可用时由 fallbackFactory fail-fast。
 * 对应服务端 InnerUserController，鉴权只走 X-Inner-Token（FeignCommonInterceptor 自动携带）。
 */
@FeignClient(name = "fitvenue-user", contextId = "userClient", fallbackFactory = UserClientFallbackFactory.class)
public interface UserClient {

    /**
     * 查询单个用户：拼场成员昵称展示、核销/风控场景取信用分与状态。
     * 用户不存在时远程返回错误码，解包后抛业务异常
     */
    @GetMapping("/inner/user/{id}")
    Result<UserDTO> getUser(@PathVariable("id") Long id);

    /**
     * 批量查询用户：拼场详情/订单列表回填多个用户信息，一次往返替代 N 次单查。
     * 返回 Map 以 userId 为 key，调用方按需取用，缺失的 key 表示用户不存在
     */
    @PostMapping("/inner/user/batch")
    Result<Map<Long, UserDTO>> batchGet(@RequestBody List<Long> ids);

    /**
     * 信用分增减（下限 0 上限 200）：订单核销 +1、拼场违约扣分等场景；
     * reason 必填，落库留痕可追溯
     */
    @PostMapping("/inner/user/credit/adjust")
    Result<Void> adjustCredit(@RequestBody AdjustCreditDTO dto);
}