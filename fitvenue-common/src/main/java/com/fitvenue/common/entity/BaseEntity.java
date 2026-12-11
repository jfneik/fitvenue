package com.fitvenue.common.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 实体公共字段：审计时间自动填充（配合 MyMetaObjectHandler，insert 填两个、update 填一个）。
 * 主键由各实体自行声明（维度表自增 IdType.AUTO，订单/团等交易对象雪花 IdType.ASSIGN_ID）；
 * 需要逻辑删除的实体（t_user/t_venue/t_coupon_template/t_order 等）自行声明 deleted 字段。
 * 对应数据库规范：所有 t_ 表必备 created_at/updated_at 两列。
 */
@Data
public abstract class BaseEntity implements Serializable {

    /** 创建时间，插入时自动填充，业务代码不赋值 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 最后更新时间，插入与更新时均自动填充 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}