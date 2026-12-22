package com.aiot.common.api;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 错误码域段规约的可执行投影（T-API-12 / ADR-0012）。
 *
 * <p>断言三件事：
 * <ol>
 *   <li>所有枚举 code 无重复；</li>
 *   <li>每个业务域码落在其「域段区间」内（映射表 = ADR-0012 域段分配表的可执行投影，不允许跳过）；</li>
 *   <li>传输语义码（code &lt; 1000）与业务域码（code ≥ 40000）的判定边界与生成器/文档一致。</li>
 * </ol>
 * 域段 = 3 位语义族前缀（DDD），区间 = [DDD*100+1, DDD*100+99]；前缀与 ADR-0012 一致。
 */
class ResultCodeTest {

    /** 传输语义码（code &lt; 1000）：对齐 HTTP 传输层语义，非域段编码。 */
    private static final Set<Integer> TRANSPORT_CODES =
            Set.of(200, 400, 401, 403, 404, 405, 429, 500, 503, 504);

    /**
     * 业务域码 → 语义族前缀（DDD）。域段分配表 = ADR-0012「域段分配表」的可执行投影。
     * 多个域可共享同一语义族前缀（如 404 资源不存在族：设备/产品/房间/租户）。
     */
    private static final Map<ResultCode, Integer> DOMAIN_PREFIX = new LinkedHashMap<>();

    static {
        DOMAIN_PREFIX.put(ResultCode.PARAM_MISSING, 400);          // 通用参数
        DOMAIN_PREFIX.put(ResultCode.REQUEST_BODY_INVALID, 400);   // 通用参数
        DOMAIN_PREFIX.put(ResultCode.PROVISION_TOKEN_INVALID, 401); // 认证鉴权（配网令牌）
        DOMAIN_PREFIX.put(ResultCode.DEVICE_NOT_FOUND, 404);       // 资源/设备
        DOMAIN_PREFIX.put(ResultCode.PRODUCT_NOT_FOUND, 404);      // 产品
        DOMAIN_PREFIX.put(ResultCode.ROOM_NOT_FOUND, 404);         // Home/Room
        DOMAIN_PREFIX.put(ResultCode.TENANT_NOT_FOUND, 404);       // 租户 tenant
        DOMAIN_PREFIX.put(ResultCode.SHADOW_VERSION_CONFLICT, 409);   // 影子
        DOMAIN_PREFIX.put(ResultCode.IDEMPOTENT_REPLAY, 409);         // 冲突/幂等
        DOMAIN_PREFIX.put(ResultCode.OTA_FIRMWARE_ALREADY_EXISTS, 409); // OTA
        DOMAIN_PREFIX.put(ResultCode.TENANT_MEMBER_EXISTS, 409);      // 租户 tenant
        DOMAIN_PREFIX.put(ResultCode.DEVICE_OFFLINE, 503);         // 依赖不可用/DLQ 运维
    }

    /** 与 scripts/gen_error_codes.py::classify 完全一致的判定规则。 */
    private static String typeOf(int code) {
        if (code < 1000) {
            return "传输语义码";
        }
        if (code >= 40000) {
            return "业务域码";
        }
        return "未分配码";
    }

    @Test
    void allCodesShouldBeUnique() {
        int[] codes = Arrays.stream(ResultCode.values()).mapToInt(ResultCode::getCode).toArray();
        assertEquals(codes.length, Arrays.stream(codes).distinct().count(),
                "ResultCode 存在重复 code");
    }

    @Test
    void everyBusinessCodeShouldFallWithinItsDomainSegment() {
        for (ResultCode rc : ResultCode.values()) {
            int code = rc.getCode();
            if (code < 1000) {
                continue; // 传输语义码由 transportCodes... 专项校验
            }
            Integer prefix = DOMAIN_PREFIX.get(rc);
            assertTrue(prefix != null,
                    "业务域码未登记域段（不允许跳过）: " + rc + "=" + code);
            assertEquals(prefix, code / 100,
                    "code " + code + " 不在其域段 " + prefix + "xx（ADR-0012 域段分配表）");
            assertTrue(code % 100 >= 1,
                    "域内序号须 ≥01（域段区间 " + prefix + "01~" + prefix + "99）: " + code);
        }
    }

    @Test
    void transportAndBusinessBoundaryShouldBeConsistent() {
        Set<Integer> allCodes = Arrays.stream(ResultCode.values())
                .map(ResultCode::getCode)
                .collect(Collectors.toSet());
        // 判定边界：任何 code 非 <1000 即 ≥40000，不得落入未分配保留段
        for (Integer code : allCodes) {
            assertTrue("传输语义码".equals(typeOf(code)) || "业务域码".equals(typeOf(code)),
                    "code 落入未分配保留段 [1000,39999]: " + code);
        }
        // 传输语义码集合须与 <1000 的实际枚举完全一致（与生成器/文档同口径）
        Set<Integer> transportActual = allCodes.stream().filter(c -> c < 1000).collect(Collectors.toSet());
        assertEquals(TRANSPORT_CODES, transportActual,
                "传输语义码（<1000）集合与规约不一致");
        // 业务域码须为 5 位
        allCodes.stream().filter(c -> c >= 40000).forEach(c ->
                assertEquals(5, String.valueOf(c).length(), "业务域码须为 5 位: " + c));
    }
}
