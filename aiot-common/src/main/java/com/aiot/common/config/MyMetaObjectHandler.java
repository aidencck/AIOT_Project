package com.aiot.common.config;

import com.aiot.common.security.RequestUserContext;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 数据库自动填充字段配置
 */
@Component
public class MyMetaObjectHandler implements MetaObjectHandler {

    // Implements [BO-P0-2]
    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        this.strictInsertFill(metaObject, "createTime", LocalDateTime.class, now);
        this.strictInsertFill(metaObject, "updateTime", LocalDateTime.class, now);
        // 如果有软删除标识，可以在这里设置默认值，例如 0 表示未删除
        this.strictInsertFill(metaObject, "isDeleted", Integer.class, 0);
        // 操作人审计：insert 时同时落 create_by 与 update_by
        String operator = currentOperator();
        this.strictInsertFill(metaObject, "createBy", String.class, operator);
        this.strictInsertFill(metaObject, "updateBy", String.class, operator);
    }

    // Implements [BO-P0-2]
    @Override
    public void updateFill(MetaObject metaObject) {
        this.strictUpdateFill(metaObject, "updateTime", LocalDateTime.class, LocalDateTime.now());
        this.strictUpdateFill(metaObject, "updateBy", String.class, currentOperator());
    }

    /**
     * 从网关透传的用户上下文解析操作人标识（null 安全）。
     *
     * <p>取值优先级：{@code globalUserId} &gt; {@code userId} &gt; {@code phone}。
     * 上下文缺失或全部为空时返回 {@code null}，绝不写入空串或占位值，避免污染审计链。</p>
     *
     * <p>Implements [BO-P0-2]</p>
     */
    private String currentOperator() {
        RequestUserContext.UserInfo user = RequestUserContext.get();
        if (user == null) {
            return null;
        }
        String operator = user.getGlobalUserId();
        if (operator != null && !operator.isBlank()) {
            return operator;
        }
        operator = user.getUserId();
        if (operator != null && !operator.isBlank()) {
            return operator;
        }
        operator = user.getPhone();
        if (operator != null && !operator.isBlank()) {
            return operator;
        }
        return null;
    }
}
