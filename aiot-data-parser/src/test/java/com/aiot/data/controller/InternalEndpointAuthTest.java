package com.aiot.data.controller;

import com.aiot.common.exception.GlobalExceptionHandler;
import com.aiot.data.config.AuthInterceptor;
import com.aiot.data.dto.ParserPublishResponse;
import com.aiot.data.knowledge.controller.InternalKnowledgeController;
import com.aiot.data.knowledge.service.KnowledgeSearchService;
import com.aiot.data.service.DataParserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * data-parser 内部端点越权否证测试。
 * Implements [AC-5]：/api/v1/internal/** 由统一拦截器保护，
 * 缺 token / 错误 token → 401 且不放行到业务；正确 token → 放行。
 */
class InternalEndpointAuthTest {

    private static final String VALID_TOKEN = "internal-secret-token-0123456789";
    private static final String WRONG_TOKEN = "internal-wrong-token-9876543210";
    private static final String PARSER_BODY =
            "{\"messageId\":\"m1\",\"deviceId\":\"d1\",\"topic\":\"t/1\",\"payload\":\"{}\"}";

    private DataParserService dataParserService;
    private KnowledgeSearchService knowledgeSearchService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        dataParserService = mock(DataParserService.class);
        when(dataParserService.parseAndPublish(any())).thenReturn(new ParserPublishResponse());
        knowledgeSearchService = mock(KnowledgeSearchService.class);

        AuthInterceptor authInterceptor = new AuthInterceptor();
        ReflectionTestUtils.setField(authInterceptor, "internalToken", VALID_TOKEN);

        mockMvc = MockMvcBuilders.standaloneSetup(
                        new InternalParserController(dataParserService),
                        new InternalKnowledgeController(knowledgeSearchService))
                .addInterceptors(authInterceptor)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void shouldRejectParserEndpointWhenInternalTokenMissing() throws Exception {
        mockMvc.perform(post("/api/v1/internal/parser/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PARSER_BODY))
                .andExpect(status().isUnauthorized());

        verify(dataParserService, never()).parseAndPublish(any());
    }

    @Test
    void shouldRejectParserEndpointWhenInternalTokenWrong() throws Exception {
        mockMvc.perform(post("/api/v1/internal/parser/messages")
                        .header("X-Internal-Token", WRONG_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PARSER_BODY))
                .andExpect(status().isUnauthorized());

        verify(dataParserService, never()).parseAndPublish(any());
    }

    @Test
    void shouldAllowParserEndpointWhenInternalTokenValid() throws Exception {
        mockMvc.perform(post("/api/v1/internal/parser/messages")
                        .header("X-Internal-Token", VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PARSER_BODY))
                .andExpect(status().isOk());

        verify(dataParserService).parseAndPublish(any());
    }

    @Test
    void shouldRejectKnowledgeEndpointWhenInternalTokenMissing() throws Exception {
        mockMvc.perform(get("/api/v1/internal/knowledge/registry"))
                .andExpect(status().isUnauthorized());

        verify(knowledgeSearchService, never()).getRegistry(any());
    }

    @Test
    void shouldAllowKnowledgeEndpointWhenInternalTokenValid() throws Exception {
        mockMvc.perform(get("/api/v1/internal/knowledge/registry")
                        .header("X-Internal-Token", VALID_TOKEN))
                .andExpect(status().isOk());

        verify(knowledgeSearchService).getRegistry(any());
    }
}
