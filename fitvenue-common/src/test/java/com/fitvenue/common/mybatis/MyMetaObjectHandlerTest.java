package com.fitvenue.common.mybatis;

import com.fitvenue.common.entity.BaseEntity;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MyMetaObjectHandlerTest {

    static class DummyEntity extends BaseEntity {
    }

    @Test
    @DisplayName("updateFill 即使实体原有 updatedAt 非空也强制刷新")
    void shouldAlwaysRefreshUpdatedAtOnUpdateFill() {
        DummyEntity entity = new DummyEntity();
        LocalDateTime old = LocalDateTime.of(2020, 1, 1, 0, 0);
        entity.setUpdatedAt(old);
        MetaObject metaObject = SystemMetaObject.forObject(entity);

        new MyMetaObjectHandler().updateFill(metaObject);

        assertTrue(entity.getUpdatedAt().isAfter(old));
    }
}
