package com.aiot.common.api;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResultCodeSpecTest {

    /** 传输语义码集合（<1000），对应 HTTP 传输层语义。 */
    private static final List<Integer> TRANSPORT_CODES =
            List.of(200, 400, 401, 403, 404, 405, 429, 500, 503, 504);

    @Test
    void allCodesShouldBeUnique() {
        List<Integer> codes = Arrays.stream(ResultCode.values())
                .map(ResultCode::getCode)
                .collect(Collectors.toList());
        Set<Integer> distinct = Set.copyOf(codes);
        assertEquals(codes.size(), distinct.size(), "ResultCode 存在重复 code: " + codes);
    }

    @Test
    void businessDomainCodesShouldBeFiveDigits() {
        Arrays.stream(ResultCode.values())
                .map(ResultCode::getCode)
                .filter(code -> code >= 40000)
                .forEach(code -> assertEquals(5, String.valueOf(code).length(),
                        "业务域码须为 5 位: " + code));
    }

    @Test
    void transportCodesShouldExistAndBeBelowThousand() {
        Set<Integer> codes = Arrays.stream(ResultCode.values())
                .map(ResultCode::getCode)
                .collect(Collectors.toSet());
        for (Integer transport : TRANSPORT_CODES) {
            assertTrue(codes.contains(transport), "缺少传输语义码: " + transport);
            assertTrue(transport < 1000, "传输语义码须 <1000: " + transport);
        }
    }
}
