package com.aiot.common.config;

import com.aiot.common.security.RequestUserContext;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * MyMetaObjectHandler 操作人审计填充单测（Implements [BO-P0-2]）。
 */
class MyMetaObjectHandlerTest {

    private final MyMetaObjectHandler handler = new MyMetaObjectHandler();

    @BeforeAll
    static void initTableInfo() {
        // 纯单测无 MyBatis 上下文，需手动初始化表元数据，否则 strictInsertFill 找不到 TableInfo。
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, TestAuditEntity.class);
    }

    @BeforeEach
    void setUp() {
        RequestUserContext.remove();
    }

    @AfterEach
    void tearDown() {
        RequestUserContext.remove();
    }

    @Test
    void insertFillShouldWriteCreateByAndUpdateByWhenContextPresent() {
        RequestUserContext.set(new RequestUserContext.UserInfo("user-1", "global-1", "13800000000"));
        TestAuditEntity entity = new TestAuditEntity();

        handler.insertFill(SystemMetaObject.forObject(entity));

        assertEquals("global-1", entity.getCreateBy());
        assertEquals("global-1", entity.getUpdateBy());
    }

    @Test
    void updateFillShouldWriteUpdateByWhenContextPresent() {
        RequestUserContext.set(new RequestUserContext.UserInfo("user-1", "global-1", "13800000000"));
        TestAuditEntity entity = new TestAuditEntity();

        handler.updateFill(SystemMetaObject.forObject(entity));

        assertEquals("global-1", entity.getUpdateBy());
    }

    @Test
    void fillShouldKeepNullWhenContextAbsent() {
        TestAuditEntity entity = new TestAuditEntity();

        handler.insertFill(SystemMetaObject.forObject(entity));
        handler.updateFill(SystemMetaObject.forObject(entity));

        assertNull(entity.getCreateBy());
        assertNull(entity.getUpdateBy());
    }

    @Test
    void insertFillShouldFallbackToPhoneWhenIdsBlank() {
        RequestUserContext.set(new RequestUserContext.UserInfo(null, null, "13800000000"));
        TestAuditEntity entity = new TestAuditEntity();

        handler.insertFill(SystemMetaObject.forObject(entity));

        assertEquals("13800000000", entity.getCreateBy());
    }

    @Test
    void fillShouldKeepNullWhenAllOperatorFieldsBlank() {
        RequestUserContext.set(new RequestUserContext.UserInfo("  ", "  ", "  "));
        TestAuditEntity entity = new TestAuditEntity();

        handler.insertFill(SystemMetaObject.forObject(entity));

        assertNull(entity.getCreateBy());
        assertNull(entity.getUpdateBy());
    }

    /**
     * 测试用审计实体：仅覆盖 createBy/updateBy 填充约定。
     */
    @TableName("test_operator_audit")
    static class TestAuditEntity {

        @TableId(type = IdType.ASSIGN_ID)
        private String id;

        @TableField(fill = FieldFill.INSERT)
        private LocalDateTime createTime;

        @TableField(fill = FieldFill.INSERT_UPDATE)
        private LocalDateTime updateTime;

        @TableField(value = "create_by", fill = FieldFill.INSERT)
        private String createBy;

        @TableField(value = "update_by", fill = FieldFill.INSERT_UPDATE)
        private String updateBy;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public LocalDateTime getCreateTime() {
            return createTime;
        }

        public void setCreateTime(LocalDateTime createTime) {
            this.createTime = createTime;
        }

        public LocalDateTime getUpdateTime() {
            return updateTime;
        }

        public void setUpdateTime(LocalDateTime updateTime) {
            this.updateTime = updateTime;
        }

        public String getCreateBy() {
            return createBy;
        }

        public void setCreateBy(String createBy) {
            this.createBy = createBy;
        }

        public String getUpdateBy() {
            return updateBy;
        }

        public void setUpdateBy(String updateBy) {
            this.updateBy = updateBy;
        }
    }
}
