package com.aiot.data.knowledge.controller;

import com.aiot.common.api.Result;
import com.aiot.common.dto.ai.AiKnowledgeImportRequest;
import com.aiot.common.dto.ai.AiKnowledgeImportResponse;
import com.aiot.common.dto.ai.AiKnowledgeRebuildRequest;
import com.aiot.common.dto.ai.AiKnowledgeRebuildResponse;
import com.aiot.common.dto.ai.AiKnowledgeRegistryResponse;
import com.aiot.common.dto.ai.AiKnowledgeSearchRequest;
import com.aiot.common.dto.ai.AiKnowledgeSearchResponse;
import com.aiot.data.knowledge.service.KnowledgeSearchService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InternalKnowledgeControllerTest {

    private final KnowledgeSearchService service = mock(KnowledgeSearchService.class);
    private final InternalKnowledgeController controller = new InternalKnowledgeController(service);

    @Test
    void shouldDelegateSearch() {
        AiKnowledgeSearchResponse payload = new AiKnowledgeSearchResponse();
        when(service.search(any())).thenReturn(payload);

        Result<AiKnowledgeSearchResponse> result = controller.search(new AiKnowledgeSearchRequest());

        assertThat(result.getData()).isSameAs(payload);
        verify(service).search(any());
    }

    @Test
    void shouldDelegateRebuild() {
        AiKnowledgeRebuildResponse payload = new AiKnowledgeRebuildResponse();
        when(service.rebuild(any())).thenReturn(payload);

        Result<AiKnowledgeRebuildResponse> result = controller.rebuild(new AiKnowledgeRebuildRequest());

        assertThat(result.getData()).isSameAs(payload);
        verify(service).rebuild(any());
    }

    @Test
    void shouldDelegateImportDocs() {
        AiKnowledgeImportResponse payload = new AiKnowledgeImportResponse();
        when(service.importDocs(any())).thenReturn(payload);

        Result<AiKnowledgeImportResponse> result = controller.importDocs(new AiKnowledgeImportRequest());

        assertThat(result.getData()).isSameAs(payload);
        verify(service).importDocs(any());
    }

    @Test
    void shouldDelegateGetRegistry() {
        AiKnowledgeRegistryResponse payload = new AiKnowledgeRegistryResponse();
        when(service.getRegistry(eq("docs"))).thenReturn(payload);

        Result<AiKnowledgeRegistryResponse> result = controller.getRegistry("docs");

        assertThat(result.getData()).isSameAs(payload);
        verify(service).getRegistry("docs");
    }
}
