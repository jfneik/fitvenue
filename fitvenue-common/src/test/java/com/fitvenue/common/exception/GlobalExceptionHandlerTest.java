package com.fitvenue.common.exception;

import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("常见 4xx 参数与上传异常均收敛为 PARAM_ERROR 而非 500")
    void shouldMapClientErrorsToParamError() {
        Result<Void> r1 = handler.handleMissingParam(new MissingServletRequestParameterException("lng", "double"));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), r1.getCode());
        assertTrue(r1.getMsg().contains("lng"));

        Result<Void> r2 = handler.handleTypeMismatch(
                new MethodArgumentTypeMismatchException("abc", Long.class, "id", null, new NumberFormatException()));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), r2.getCode());

        Result<Void> r3 = handler.handleMethodNotSupported(new HttpRequestMethodNotSupportedException("DELETE"));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), r3.getCode());

        Result<Void> r4 = handler.handleMaxUploadSize(new MaxUploadSizeExceededException(1024));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), r4.getCode());

        Result<Void> r5 = handler.handleMissingPart(new MissingServletRequestPartException("file"));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), r5.getCode());
    }
}
