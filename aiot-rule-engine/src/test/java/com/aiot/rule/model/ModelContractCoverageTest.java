package com.aiot.rule.model;

import com.aiot.rule.notify.NotificationMessage;
import com.aiot.rule.notify.NotificationResult;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 领域值对象（Lombok {@code @Data}）的 equals/hashCode/toString 契约覆盖。
 *
 * <p>面向每个值对象系统性触发其生成代码的判定分支：{@code o == this}、{@code instanceof}
 * 短路、逐字段的三元空值判定（{@code this$f == null ? other$f != null : !this$f.equals(other$f)}）
 * 与 hashCode 的空值分支。通过反射逐字段构造「全空 / 单字段非空 / 全非空」三种实例，
 * 无需为每个类手写大量重复样板，且完全确定性。</p>
 */
class ModelContractCoverageTest {

    private static final List<Class<?>> VALUE_TYPES = List.of(
            AlarmRecord.class,
            WorkOrderRecord.class,
            RuleDefinition.class,
            AiDiagnosisRecord.class,
            AiCaseMaterializationTask.class,
            AiMysqlWriteOutboxTask.class,
            AiCaseRecord.class,
            AuditRecord.class,
            AiFeedbackRecord.class,
            NotificationMessage.class,
            NotificationResult.class);

    @Test
    void shouldSatisfyEqualsHashCodeToStringContracts() throws Exception {
        for (Class<?> type : VALUE_TYPES) {
            exerciseValueType(type);
        }
    }

    private void exerciseValueType(Class<?> type) throws Exception {
        Object full = newInstance(type, false);
        Object fullCopy = newInstance(type, false);
        Object allNull = newInstance(type, true);
        Object allNullCopy = newInstance(type, true);

        // equals: o == this 为 true 分支
        assertTrue(full.equals(full));
        // equals: instanceof / null 短路为 false 分支
        assertFalse(full.equals(null));
        assertFalse(full.equals("not-a-" + type.getSimpleName()));
        // equals: 内容相等走逐字段相等路径；hashCode 一致
        assertEquals(full, fullCopy);
        assertEquals(full.hashCode(), fullCopy.hashCode());
        // equals + hashCode: 全空内容
        assertEquals(allNull, allNullCopy);
        allNull.hashCode();
        // equals: 首个字段即不同
        assertNotEquals(full, allNull);

        // 逐字段：全空实例 vs 「仅该字段非空」实例，覆盖 other$f != null 的 true 分支
        for (Field field : instanceFields(type)) {
            Object single = newInstance(type, true);
            field.setAccessible(true);
            field.set(single, sample(field.getType()));
            allNull.equals(single);
            full.equals(single);
            single.hashCode();
        }

        // toString: 非空与全空内容均需可渲染
        assertNotNull(full.toString());
        assertNotNull(allNull.toString());
    }

    private static List<Field> instanceFields(Class<?> type) {
        List<Field> fields = new ArrayList<>();
        for (Field field : type.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) {
                continue;
            }
            fields.add(field);
        }
        return fields;
    }

    private static Object newInstance(Class<?> type, boolean nullAll) throws Exception {
        Object instance = type.getDeclaredConstructor().newInstance();
        for (Field field : instanceFields(type)) {
            field.setAccessible(true);
            field.set(instance, nullAll ? primitiveDefault(field.getType()) : sample(field.getType()));
        }
        return instance;
    }

    private static Object primitiveDefault(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) {
            return Boolean.FALSE;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == double.class) {
            return 0d;
        }
        return null;
    }

    private static Object sample(Class<?> type) {
        if (type == String.class) {
            return "sample-value";
        }
        if (type == Long.class || type == long.class) {
            return 7L;
        }
        if (type == Integer.class || type == int.class) {
            return 7;
        }
        if (type == Double.class || type == double.class) {
            return 1.5d;
        }
        if (type == Boolean.class || type == boolean.class) {
            return Boolean.TRUE;
        }
        return null;
    }
}
