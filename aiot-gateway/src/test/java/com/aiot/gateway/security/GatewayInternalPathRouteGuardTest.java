package com.aiot.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.util.AntPathMatcher;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 网关内部路径路由护栏测试。
 * Implements [AC-6]：{@code /api/v1/internal/**} 不得命中任何网关路由谓词——
 * 把「靠没配路由实现的不可达」升级为「有测试守护的显式约束」。
 *
 * <p>断言直接解析 {@code src/main/resources/application.yml} 的
 * {@code spring.cloud.gateway.routes[*].predicates} 中的 {@code Path=} 谓词，
 * 若有人新增内部路由谓词则测试失败。</p>
 */
class GatewayInternalPathRouteGuardTest {

    private static final String INTERNAL_PATH = "/api/v1/internal/knowledge/registry";
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    @Test
    void shouldNotRouteInternalPathToAnyDownstream() {
        List<String> patterns = loadPathPredicates();

        // 解析健全性：必须解析出非空路由谓词集合，避免空解析造成假绿
        assertFalse(patterns.isEmpty(), "未解析到任何网关 Path 谓词，配置解析可能失效");

        for (String pattern : patterns) {
            assertFalse(PATH_MATCHER.match(pattern, INTERNAL_PATH),
                    "内部路径不得命中任何网关路由谓词，但命中: " + pattern);
        }

        // 反向健全性：一条已知公网路径应被某个谓词命中（证明匹配逻辑有效）
        assertTrue(patterns.stream().anyMatch(p -> PATH_MATCHER.match(p, "/api/v1/devices/123")),
                "已知公网路径 /api/v1/devices/123 应命中某路由谓词");
    }

    @SuppressWarnings("unchecked")
    private List<String> loadPathPredicates() {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("application.yml")) {
            assertNotNull(in, "未找到 application.yml");
            Map<String, Object> root = new Yaml().load(in);
            Map<String, Object> spring = (Map<String, Object>) root.get("spring");
            Map<String, Object> cloud = (Map<String, Object>) spring.get("cloud");
            Map<String, Object> gateway = (Map<String, Object>) cloud.get("gateway");
            List<Map<String, Object>> routes = (List<Map<String, Object>>) gateway.get("routes");

            List<String> patterns = new ArrayList<>();
            for (Map<String, Object> route : routes) {
                List<String> predicates = (List<String>) route.get("predicates");
                if (predicates == null) {
                    continue;
                }
                for (String predicate : predicates) {
                    if (predicate != null && predicate.startsWith("Path=")) {
                        for (String p : predicate.substring("Path=".length()).split(",")) {
                            String trimmed = p.trim();
                            if (!trimmed.isEmpty()) {
                                patterns.add(trimmed);
                            }
                        }
                    }
                }
            }
            return patterns;
        } catch (Exception e) {
            throw new IllegalStateException("加载/解析网关 application.yml 失败", e);
        }
    }
}
