package com.fitvenue.user.service;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fitvenue.common.auth.JwtUtil;
import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.user.dto.LoginDTO;
import com.fitvenue.user.dto.RegisterDTO;
import com.fitvenue.user.dto.CodeDTO;
import com.fitvenue.user.entity.User;
import com.fitvenue.user.mapper.UserMapper;
import com.fitvenue.user.vo.LoginVO;
import com.fitvenue.user.vo.UserVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 认证服务：验证码、注册、登录。
 * 安全设计：BCrypt 慢哈希存储密码（自带随机盐，抗彩虹表）、验证码一次性消费（Lua 比对+删除原子化）、
 * 登录失败统一文案 + 恒定耗时（防账号枚举与时间侧信道）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final StringRedisTemplate redisTemplate;
    private final JwtUtil jwtUtil;

    /**
     * 用户不存在时用于对齐耗时的假密文（同样是合法 BCrypt 格式，计算成本与真校验一致）。
     * 目的：让"用户不存在"与"密码错误"两个分支的响应耗时相同，攻击者无法靠时间差枚举有效用户名。
     */
    private static final String DUMMY_BCRYPT_HASH = "$2a$10$mPTAZ4AzrZiKLwfTKasnEuB8syCVwd6S6MQkswPOm1Kid4lAKYLsC";

    /**
     * 验证码一次性消费 Lua 脚本：GET 与比对结果成立时 DEL，否则不动。
     * 为什么不用"先 GET 再 DEL"：两步之间存在窗口，同一验证码可被并发请求各用一次（注册出多个账号）；
     * 单脚本在 Redis 单线程内原子执行，先到者消费成功，后到者返回 0。
     */
    private static final DefaultRedisScript<Long> CMP_DEL_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) else return 0 end",
            Long.class);

    /**
     * 发送验证码（模拟短信）。演示实现直接返回验证码并把日志打出来，
     * 生产环境必须接入短信服务商且绝不能把验证码返回给前端。
     * TTL 5 分钟；重复发送直接覆盖旧码（旧码作废，天然只保留最新一个）。
     * 频控：同手机号 60 秒内仅允许发送一次（SETNX 频控键）——前端倒计时只是体验层，
     * 接口层必须有服务端频控，防止绕过前端脚本轰炸短信。
     */
    public String sendCode(CodeDTO dto) {
        String limitKey = String.format(RedisKeyConstants.USER_CODE_SEND_LIMIT, dto.getPhone());
        Boolean first = redisTemplate.opsForValue().setIfAbsent(limitKey, "1", 60, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(first)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "发送过于频繁，请 60 秒后再试");
        }
        String code = RandomUtil.randomNumbers(6);
        redisTemplate.opsForValue().set(
                String.format(RedisKeyConstants.USER_CODE, dto.getPhone()), code, 5, TimeUnit.MINUTES);
        // 日志脱敏：手机号只留前 3 后 4（演示场景验证码入日志便于联调，生产环境禁止）
        log.info("[模拟短信] 手机号: {}****{} 验证码: {}****", dto.getPhone().substring(0, 3), dto.getPhone().substring(7), code.substring(0, 2));
        return code;
    }

    /**
     * 注册：验证码一次性校验 → 用户名查重 → BCrypt 加密落库。
     * 验证码用 Lua"比对+删除"原子消费：正确则被当前请求独占消费，错误则保留供重试；
     * 用户名查重是体验优化，真正的并发防线是 username 唯一键（DuplicateKeyException 兜底）。
     * BCrypt.gensalt 每次生成随机盐，同一密码两次注册密文不同，防彩虹表批量碰撞。
     */
    @Transactional(rollbackFor = Exception.class)
    public void register(RegisterDTO dto) {
        // 先查重用户名再消费验证码，避免因用户名已占用导致用户有效验证码被白白销毁
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getUsername, dto.getUsername()));
        if (exists != null && exists > 0) {
            throw new BusinessException(ErrorCode.USER_ALREADY_EXISTS);
        }

        // 校验验证码（一次性使用）：Lua 原子"GET 比对成功才 DEL"，返回 1=消费成功 0=码无效/已被消费
        String codeKey = String.format(RedisKeyConstants.USER_CODE, dto.getPhone());
        Long consumed = redisTemplate.execute(CMP_DEL_SCRIPT, List.of(codeKey), dto.getCode());
        if (consumed == null || consumed != 1) {
            throw new BusinessException(ErrorCode.CODE_ERROR);
        }

        User user = new User();
        user.setUsername(dto.getUsername());
        // BCrypt 慢哈希 + 随机盐：即使拖库也无法反查明文或用彩虹表批量破解
        user.setPassword(BCrypt.hashpw(dto.getPassword(), BCrypt.gensalt()));
        user.setNickname(dto.getNickname());
        user.setPhone(dto.getPhone());
        user.setGender(0);
        user.setRole("USER");
        user.setCreditScore(100);
        user.setStatus(1);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            // 唯一键兜底：并发注册同名用户
            throw new BusinessException(ErrorCode.USER_ALREADY_EXISTS);
        }
        log.info("用户注册成功 userId={} username={}", user.getId(), user.getUsername());
    }

    /**
     * 登录：BCrypt 校验 → 状态校验 → 签发 JWT。
     * 账号枚举防护（两层）：
     * 1. "用户不存在"与"密码错误"返回同一个 PASSWORD_ERROR 文案；
     * 2. 用户不存在时仍执行一次等价 BCrypt 计算（假密文），对齐两个分支的响应耗时，
     *    防止攻击者通过时间差探测用户名是否存在（BCrypt 单次约几十毫秒，差异极易测量）。
     */
    public LoginVO login(LoginDTO dto) {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, dto.getUsername()));
        // 用户不存在与密码错误统一提示，避免账号枚举；不存在时对假密文做等价校验对齐耗时
        boolean passwordOk;
        if (user == null || user.getPassword() == null) {
            BCrypt.checkpw(dto.getPassword(), DUMMY_BCRYPT_HASH);
            passwordOk = false;
        } else {
            try {
                passwordOk = BCrypt.checkpw(dto.getPassword(), user.getPassword());
            } catch (IllegalArgumentException e) {
                log.warn("用户密码密文格式异常 userId={}", user.getId());
                passwordOk = false;
            }
        }
        if (!passwordOk) {
            throw new BusinessException(ErrorCode.PASSWORD_ERROR);
        }
        if (Integer.valueOf(0).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.USER_DISABLED);
        }
        // JWT 载荷仅含身份三要素（userId/username/role），敏感信息不进 token
        String token = jwtUtil.createToken(user.getId(), user.getUsername(), user.getRole());
        log.info("用户登录成功 userId={} username={}", user.getId(), user.getUsername());

        // token + 拍平的用户摘要（前端解构 const { token, ...userInfo } = data）
        UserVO summary = toVO(user);
        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setId(summary.getId());
        vo.setUsername(summary.getUsername());
        vo.setNickname(summary.getNickname());
        vo.setPhone(summary.getPhone());
        vo.setAvatar(summary.getAvatar());
        vo.setGender(summary.getGender());
        vo.setRole(summary.getRole());
        vo.setCreditScore(summary.getCreditScore());
        return vo;
    }

    /**
     * User → UserVO 转换：剔除 password 等敏感字段，只输出可公开信息
     */
    public UserVO toVO(User user) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setPhone(user.getPhone());
        vo.setAvatar(user.getAvatar());
        vo.setGender(user.getGender());
        vo.setRole(user.getRole());
        vo.setCreditScore(user.getCreditScore());
        return vo;
    }
}