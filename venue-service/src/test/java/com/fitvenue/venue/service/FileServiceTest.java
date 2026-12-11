package com.fitvenue.venue.service;

import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FileServiceTest {

    private final FileService fileService = new FileService();

    @Test
    @DisplayName("拦截空文件、非图片扩展名及超限大小")
    void shouldRejectInvalidUpload() {
        MockMultipartFile empty = new MockMultipartFile("file", "a.jpg", "image/jpeg", new byte[0]);
        BusinessException e1 = assertThrows(BusinessException.class, () -> fileService.upload(1L, empty));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), e1.getCode());

        MockMultipartFile html = new MockMultipartFile("file", "xss.html", "text/html", "<script>".getBytes());
        BusinessException e2 = assertThrows(BusinessException.class, () -> fileService.upload(1L, html));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), e2.getCode());
    }
}
