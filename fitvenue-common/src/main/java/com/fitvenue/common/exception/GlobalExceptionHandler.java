package com.fitvenue.common.exception;

import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.Result;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理器（经 AutoConfiguration.imports 自动装配到各业务服务）：
 * 所有异常在最外层统一收敛为 {@link Result} 结构——业务异常返回明确的业务错误码与提示；
 * 其余未知异常一律收敛为 SYSTEM_ERROR，避免把堆栈、SQL 等内部信息泄露给前端。
 * 分层兜底的取舍：越具体的异常越靠前匹配，给用户可读的提示；兜底 Exception 只打日志返回模糊提示。
 * 仅在 Servlet 环境装配（网关为 WebFlux，不加载本类，避免引入 spring-webmvc 类）。
 */
@Slf4j
@RestControllerAdvice
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class GlobalExceptionHandler {

    /**
     * 业务异常：Service 层抛出的带错误码异常，属于"预期内失败"。
     * 用 warn 级别记录即可（不是系统故障），msg 原样返回给前端（如"手慢了，所选时段刚被抢完"）。
     */
    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusiness(BusinessException e) {
        log.warn("业务异常: code={}, msg={}", e.getCode(), e.getMessage());
        return Result.fail(e.getCode(), e.getMessage());
    }

    /**
     * 表单/对象绑定校验失败（@Valid 修饰 DTO 时的字段校验）。
     * 用户输入问题不该打错误堆栈，取第一条字段错误拼成提示即可；
     * 只取第一条是因为对用户来说逐条提示意义不大，先改先试。
     */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBind(BindException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .orElse(ErrorCode.PARAM_ERROR.getMsg());
        return Result.fail(ErrorCode.PARAM_ERROR, msg);
    }

    /**
     * 单参数校验失败（@Validated 修饰 Controller 类 + 方法参数上的注解，如 @RequestParam @Min）。
     * 与 BindException 是两套校验入口（方法级校验由 MethodValidationInterceptor 抛出），
     * 必须分别兜底，否则会落到最外层 Exception 变成"系统繁忙"。
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result<Void> handleConstraint(ConstraintViolationException e) {
        String msg = e.getConstraintViolations().stream()
                .findFirst()
                .map(v -> v.getMessage())
                .orElse(ErrorCode.PARAM_ERROR.getMsg());
        return Result.fail(ErrorCode.PARAM_ERROR, msg);
    }

    /**
     * 请求体不可读：JSON 格式错误、类型不匹配（如日期格式不符合全局约定）。
     * 返回 PARAM_ERROR 而非系统错误，让前端开发者能立刻定位是请求体问题；
     * 不返回 e.getMessage()，因为其中可能包含类名等内部细节。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleNotReadable(HttpMessageNotReadableException e) {
        return Result.fail(ErrorCode.PARAM_ERROR, "请求体格式错误");
    }

    /**
     * 数据库唯一键冲突：覆盖秒杀/幂等类场景下并发重复插入（如重复领券、重复打卡）。
     * 业务代码里的显式查重拦不住并发窗口，唯一键是最后防线；
     * 兜在这里把底层 SQL 异常转成用户可理解的"重复提交"提示，避免 500。
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public Result<Void> handleDuplicateKey(DuplicateKeyException e) {
        log.warn("唯一键冲突: {}", e.getMessage());
        return Result.fail(ErrorCode.PARAM_ERROR, "重复提交或数据已存在");
    }

    /**
     * 静态资源/映射不存在的 404。Boot 3.2 起未匹配到处理器会抛 NoResourceFoundException，
     * 不兜底的话会落到 Exception 变成 500"系统繁忙"，语义错误；这里返回 NOT_FOUND。
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public Result<Void> handleNotFound(NoResourceFoundException e) {
        return Result.fail(ErrorCode.NOT_FOUND);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public Result<Void> handleMethodValidation(HandlerMethodValidationException e) {
        String msg = e.getAllErrors().stream()
                .findFirst()
                .map(err -> err.getDefaultMessage() != null ? err.getDefaultMessage() : ErrorCode.PARAM_ERROR.getMsg())
                .orElse(ErrorCode.PARAM_ERROR.getMsg());
        log.warn("方法参数校验失败: {}", msg);
        return Result.fail(ErrorCode.PARAM_ERROR, msg);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<Void> handleMissingParam(MissingServletRequestParameterException e) {
        log.warn("缺少请求参数: {}", e.getParameterName());
        return Result.fail(ErrorCode.PARAM_ERROR, "缺少必要参数: " + e.getParameterName());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<Void> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        log.warn("参数类型不匹配: name={}", e.getName());
        return Result.fail(ErrorCode.PARAM_ERROR, "参数格式错误: " + e.getName());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Result<Void> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.warn("不支持的请求方法: {}", e.getMethod());
        return Result.fail(ErrorCode.PARAM_ERROR, "不支持的请求方法: " + e.getMethod());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<Void> handleMaxUploadSize(MaxUploadSizeExceededException e) {
        log.warn("上传文件超过大小限制");
        return Result.fail(ErrorCode.PARAM_ERROR, "上传文件超过大小限制");
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public Result<Void> handleMissingPart(MissingServletRequestPartException e) {
        log.warn("缺少上传文件参数: {}", e.getRequestPartName());
        return Result.fail(ErrorCode.PARAM_ERROR, "缺少上传文件: " + e.getRequestPartName());
    }

    /**
     * 兜底：所有未预期的异常统一按系统错误处理。
     * 必须以 error 级别记录完整堆栈（这是排查线上问题的唯一线索），
     * 但对外只返回模糊提示，防止堆栈/SQL/中间件信息泄露。
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e) {
        log.error("系统异常", e);
        return Result.fail(ErrorCode.SYSTEM_ERROR);
    }
}