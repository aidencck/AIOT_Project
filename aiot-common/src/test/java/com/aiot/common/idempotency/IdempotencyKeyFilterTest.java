package com.aiot.common.idempotency;

import com.aiot.common.api.ResultCode;
import com.aiot.common.config.RedisUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link IdempotencyKeyFilter} 单元测试（AC-1 ~ AC-7）。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IdempotencyKeyFilterTest {

    @Mock
    private RedisUtils redisUtils;

    @Mock
    private FilterChain filterChain;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private IdempotencyKeyFilter filter;

    private static final String HEADER = "Idempotency-Key";
    private static final String KEY = "req-123";
    private static final String REDIS_KEY = "aiot:api:idem:req-123";

    @BeforeEach
    void setUp() {
        filter = new IdempotencyKeyFilter(redisUtils, objectMapper);
        // 构造器注入依赖；@Value 字段此处以测试值显式注入
        ReflectionTestUtils.setField(filter, "enabled", true);
        ReflectionTestUtils.setField(filter, "headerName", HEADER);
        ReflectionTestUtils.setField(filter, "ttlSeconds", 1800L);
    }

    private MockHttpServletRequest request(String method, String header) {
        MockHttpServletRequest req = new MockHttpServletRequest(method, "/api/v1/devices");
        if (header != null) {
            req.addHeader(HEADER, header);
        }
        return req;
    }

    @Test
    void shouldPassThroughWhenMethodNotWritable_AC3() throws Exception {
        MockHttpServletRequest request = request("GET", KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(redisUtils);
    }

    @Test
    void shouldPassThroughWhenHeaderMissing_AC3() throws Exception {
        MockHttpServletRequest request = request("POST", null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(redisUtils);
    }

    @Test
    void shouldPassThroughWhenDisabled_AC5() throws Exception {
        ReflectionTestUtils.setField(filter, "enabled", false);
        MockHttpServletRequest request = request("POST", KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(redisUtils);
    }

    @Test
    void shouldProceedWhenKeyClaimedSuccessfully_AC1_AC6() throws Exception {
        when(redisUtils.buildKey("api", "idem", KEY)).thenReturn(REDIS_KEY);
        when(redisUtils.setIfAbsentString(REDIS_KEY, "1", 1800L, TimeUnit.SECONDS)).thenReturn(true);
        MockHttpServletRequest request = request("POST", KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(redisUtils).buildKey("api", "idem", KEY);
        verify(redisUtils).setIfAbsentString(REDIS_KEY, "1", 1800L, TimeUnit.SECONDS);
        verify(filterChain).doFilter(request, response);
        verify(redisUtils, never()).releaseIfHeld(anyString(), anyString());
    }

    @Test
    void shouldReturn409WhenDuplicateKey_AC2() throws Exception {
        when(redisUtils.buildKey("api", "idem", KEY)).thenReturn(REDIS_KEY);
        when(redisUtils.setIfAbsentString(REDIS_KEY, "1", 1800L, TimeUnit.SECONDS)).thenReturn(false);
        MockHttpServletRequest request = request("POST", KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertEquals(409, response.getStatus());
        assertTrue(response.getContentType() != null
                && response.getContentType().startsWith("application/json"));
        JsonNode body = objectMapper.readTree(response.getContentAsString());
        assertEquals(40902, body.get("code").asInt());
        assertEquals(ResultCode.IDEMPOTENT_REPLAY.getCode(), body.get("code").asInt());
        assertTrue(response.getContentAsString().contains("\"code\":40902"));
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void shouldReleaseKeyWhenChainThrows_AC4() throws Exception {
        when(redisUtils.buildKey("api", "idem", KEY)).thenReturn(REDIS_KEY);
        when(redisUtils.setIfAbsentString(REDIS_KEY, "1", 1800L, TimeUnit.SECONDS)).thenReturn(true);
        doThrow(new ServletException("boom")).when(filterChain).doFilter(any(), any());
        MockHttpServletRequest request = request("POST", KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThrows(ServletException.class, () -> filter.doFilter(request, response, filterChain));

        verify(redisUtils).releaseIfHeld(REDIS_KEY, "1");
    }

    @Test
    void shouldReleaseKeyWhenResponseIsServerError_AC4() throws Exception {
        when(redisUtils.buildKey("api", "idem", KEY)).thenReturn(REDIS_KEY);
        when(redisUtils.setIfAbsentString(REDIS_KEY, "1", 1800L, TimeUnit.SECONDS)).thenReturn(true);
        doAnswer(invocation -> {
            MockHttpServletResponse resp = invocation.getArgument(1);
            resp.setStatus(500);
            return null;
        }).when(filterChain).doFilter(any(), any());
        MockHttpServletRequest request = request("POST", KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertEquals(500, response.getStatus());
        verify(redisUtils).releaseIfHeld(REDIS_KEY, "1");
    }

    @Test
    void shouldUseConfiguredTtl_AC7() throws Exception {
        ReflectionTestUtils.setField(filter, "ttlSeconds", 900L);
        when(redisUtils.buildKey("api", "idem", KEY)).thenReturn(REDIS_KEY);
        when(redisUtils.setIfAbsentString(REDIS_KEY, "1", 900L, TimeUnit.SECONDS)).thenReturn(true);
        MockHttpServletRequest request = request("POST", KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(redisUtils).setIfAbsentString(REDIS_KEY, "1", 900L, TimeUnit.SECONDS);
    }
}
