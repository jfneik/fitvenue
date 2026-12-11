package com.fitvenue.user.controller;

import com.fitvenue.common.context.UserContext;
import com.fitvenue.common.result.Result;
import com.fitvenue.user.dto.UpdateUserDTO;
import com.fitvenue.user.service.CheckinService;
import com.fitvenue.user.service.UserService;
import com.fitvenue.user.vo.CheckinCalendarVO;
import com.fitvenue.user.vo.UserVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 用户接口：个人信息、运动打卡（需登录）
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final CheckinService checkinService;

    /**
     * 当前登录用户详情
     */
    @GetMapping("/me")
    public Result<UserVO> me() {
        return Result.ok(userService.getMe(UserContext.getUserId()));
    }

    /**
     * 修改个人信息（昵称/头像/性别，传什么改什么）
     */
    @PutMapping("/me")
    public Result<Void> updateMe(@Valid @RequestBody UpdateUserDTO dto) {
        userService.updateMe(UserContext.getUserId(), dto);
        return Result.ok();
    }

    /**
     * 每日运动打卡（BitMap 置位 + DB 落库；重复打卡报错）
     */
    @PostMapping("/checkin")
    public Result<Void> checkin() {
        checkinService.checkin(UserContext.getUserId());
        return Result.ok();
    }

    /**
     * 打卡日历：month 缺省为当月；返回当月打卡日、累计天数与连续天数
     */
    @GetMapping("/checkin/calendar")
    public Result<CheckinCalendarVO> checkinCalendar(
            @RequestParam(value = "month", required = false) String month) {
        String m = month == null || month.isBlank()
                ? LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"))
                : month;
        return Result.ok(checkinService.calendar(UserContext.getUserId(), m));
    }
}