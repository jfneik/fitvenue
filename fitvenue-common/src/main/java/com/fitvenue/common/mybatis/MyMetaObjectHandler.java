package com.fitvenue.common.mybatis;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;

import java.time.LocalDateTime;

/**
 * 审计字段自动填充器（MyBatis-Plus MetaObjectHandler）：
 * 配合 BaseEntity 上的 {@code @TableField(fill=...)} 声明，在 insert 时填充 created_at/updated_at，
 * update 时填充 updated_at，业务代码无需手动赋值，保证审计时间一致。
 * 使用 strict 系列方法：仅当实体上存在该属性且当前值为 null 时才填充，
 * 不会覆盖显式赋值，也不会对不含这些字段的实体报错。
 */
public class MyMetaObjectHandler implements MetaObjectHandler {

    /**
     * 插入填充：created_at 与 updated_at 都取同一时刻 now，
     * 保证新建记录两个时间一致，语义为"创建时间=最后更新时间"
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        strictInsertFill(metaObject, "createdAt", LocalDateTime.class, now);
        strictInsertFill(metaObject, "updatedAt", LocalDateTime.class, now);
    }

    /**
     * 更新填充：始终刷新 updated_at（已加载实体 updatedAt 非空时也强制更新）
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        if (metaObject.hasSetter("updatedAt")) {
            setFieldValByName("updatedAt", LocalDateTime.now(), metaObject);
        }
    }
}