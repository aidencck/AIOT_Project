package com.aiot.auth.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 内部 token 鉴权过滤器回归测试。
 * 覆盖：/api/v1/internal/** 携带正确 token 放行 / 缺失或错误 token 返回 401。
 */
class InternalTokenAuthFilterTest {

    // 长度 >= 24，满足过滤器校验阈值
    private static final String VALID_TOKEN = "inner-token-2026-0123456789";

    private InternalTokenAuthFilter filter;

    @BeforeEach
    void setUp() {
        filter = new InternalTokenAuthFilter();
        ReflectionTestUtils.setField(filter, "internalToken", VALID_TOKEN);
    }

    @Test
    void shouldPassThroughInternalRequestWithValidToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                "/api/v1/internal/homes/home-1/permission/check");
        request.addHeader("X-Internal-Token", VALID_TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        // 请求被放行 -> 过滤器链继续执行
        assertNotNull(chain.getRequest());
    }

    @Test
    void shouldRejectInternalRequestWhenTokenMissing() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                "/api/v1/internal/homes/home-1/permission/check");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":401"));
        // 请求被拦截 -> 过滤器链未继续执行
        assertNull(chain.getRequest());
    }

    @Test
    void shouldRejectInternalRequestWhenTokenMismatch() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                "/api/v1/internal/homes/home-1/permission/check");
        request.addHeader("X-Internal-Token", "wrong-token-0000000000000000");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void shouldNotGuardNonInternalPath() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/health");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        // 非内部接口路径：即使无 token 也直接放行
        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest());
    }
}
