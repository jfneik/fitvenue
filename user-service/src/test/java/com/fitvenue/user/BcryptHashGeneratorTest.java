package com.fitvenue.user;

import cn.hutool.crypto.digest.BCrypt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 守护测试：校验 docker/mysql/init/01-user.sql 中演示账号（admin/demo，明文 123456）的 BCrypt 密文。
 * 若更换初始密码，需用 BCrypt.hashpw 重新生成密文并同步修改 01-user.sql。
 */
class BcryptHashGeneratorTest {

    private static final String PRESET_HASH = "$2a$10$mPTAZ4AzrZiKLwfTKasnEuB8syCVwd6S6MQkswPOm1Kid4lAKYLsC";

    @Test
    @DisplayName("初始密码密文与SQL一致：演示账号明文 123456 与 SQL 中密文匹配，防止密文被误改导致初始账号无法登录")
    void presetHashShouldMatchSql() {
        assertTrue(BCrypt.checkpw("123456", PRESET_HASH));
    }
}