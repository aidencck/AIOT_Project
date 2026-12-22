package com.aiot.device.support;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 物模型 JSON Schema 强校验器（Implements [AC-1.2]）。
 *
 * <p>在 {@link DeviceModelStandardizer} 标准化之后、落库之前执行，拦截结构非法 / 版本不受支持 /
 * 标识符重复 / dataType 非法的物模型，避免脏数据进入产品定义并向下游（Edge / 规则引擎 / AI）扩散。</p>
 *
 * <p>校验维度：</p>
 * <ol>
 *     <li>根节点必须是 JSON 对象；</li>
 *     <li>{@code schema} 必须等于受支持的契约版本；</li>
 *     <li>{@code properties}/{@code events}/{@code services} 若存在必须是数组；</li>
 *     <li>数组元素若声明 {@code identifier}，必须符合命名规范且全模型唯一；</li>
 *     <li>{@code properties} 元素若声明 {@code dataType}，其 {@code type} 必须属于受控词表。</li>
 * </ol>
 */
@Component
public class ThingModelValidator {

    /** 受支持的物模型契约版本（与 DeviceModelStandardizer 的 schema 对齐）。 */
    public static final String SUPPORTED_SCHEMA = "aiot.device-model/v1";

    private static final Pattern IDENTIFIER_PATTERN = Pattern.compile("^[A-Za-z0-9_]{1,64}$");
    private static final Set<String> ALLOWED_DATA_TYPES = Set.of(
            "int", "float", "double", "bool", "text", "date", "enum", "struct", "array"
    );
    private static final String[] SECTIONS = {"properties", "events", "services"};

    private final ObjectMapper objectMapper;

    public ThingModelValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 强校验物模型 JSON，任何不合规立即抛出 {@link BusinessException}。
     *
     * @param thingModelJson 已标准化（或待标准化）的物模型 JSON
     */
    public void validate(String thingModelJson) {
        if (!StringUtils.hasText(thingModelJson)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "物模型 thingModelJson 不能为空");
        }
        JsonNode root = parse(thingModelJson);
        if (!root.isObject()) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "物模型 thingModelJson 必须是 JSON 对象");
        }
        String schema = root.path("schema").asText("");
        if (!SUPPORTED_SCHEMA.equals(schema)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED,
                    String.format("物模型 schema 版本不受支持: %s，期望: %s",
                            StringUtils.hasText(schema) ? schema : "<缺失>", SUPPORTED_SCHEMA));
        }
        Set<String> identifiers = new HashSet<>();
        validateSection(root.get("properties"), "properties", identifiers, true);
        validateSection(root.get("events"), "events", identifiers, false);
        validateSection(root.get("services"), "services", identifiers, false);
    }

    private JsonNode parse(String thingModelJson) {
        try {
            JsonNode root = objectMapper.readTree(thingModelJson);
            if (root == null || root.isNull()) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED, "物模型 thingModelJson 不能为空");
            }
            return root;
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "物模型 thingModelJson 不是合法 JSON");
        }
    }

    private void validateSection(JsonNode section, String sectionName, Set<String> identifiers, boolean validateDataType) {
        if (section == null || section.isNull()) {
            return;
        }
        if (!section.isArray()) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED,
                    String.format("物模型 %s 必须是数组", sectionName));
        }
        for (JsonNode entry : section) {
            if (!entry.isObject()) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED,
                        String.format("物模型 %s 元素必须是 JSON 对象", sectionName));
            }
            validateIdentifier(entry, sectionName, identifiers);
            if (validateDataType && entry.has("dataType")) {
                validateDataType(entry.get("dataType"));
            }
        }
    }

    private void validateIdentifier(JsonNode entry, String sectionName, Set<String> identifiers) {
        String identifier = entry.path("identifier").asText("");
        if (!StringUtils.hasText(identifier)) {
            // 兼容宽松历史物模型：未声明 identifier 的元素跳过唯一性校验（仍保留结构校验）
            return;
        }
        if (!IDENTIFIER_PATTERN.matcher(identifier).matches()) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED,
                    String.format("物模型 %s 标识符非法(仅允许字母/数字/下划线，长度1-64): %s", sectionName, identifier));
        }
        if (!identifiers.add(identifier)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED,
                    String.format("物模型标识符重复: %s", identifier));
        }
    }

    private void validateDataType(JsonNode dataType) {
        if (!dataType.isObject()) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "物模型 dataType 必须是 JSON 对象");
        }
        String type = dataType.path("type").asText("");
        if (!StringUtils.hasText(type)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "物模型 dataType.type 不能为空");
        }
        if (!ALLOWED_DATA_TYPES.contains(type.toLowerCase(Locale.ROOT))) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED,
                    String.format("物模型 dataType.type 非法: %s，受控词表: %s", type, ALLOWED_DATA_TYPES));
        }
    }

    /** 供上层枚举全部 section 名称（契约自证/文档同步使用）。 */
    public static String[] sections() {
        return SECTIONS.clone();
    }
}
