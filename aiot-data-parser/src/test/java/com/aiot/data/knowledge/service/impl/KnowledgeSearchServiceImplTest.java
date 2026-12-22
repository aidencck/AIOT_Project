package com.aiot.data.knowledge.service.impl;

import com.aiot.common.dto.ai.AiKnowledgeSearchRequest;
import com.aiot.common.dto.ai.AiKnowledgeSearchResponse;
import com.aiot.data.knowledge.model.KnowledgeChunk;
import com.aiot.data.knowledge.repository.KnowledgeChunkRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KnowledgeSearchServiceImplTest {

    @Test
    void shouldUseCachedProductKnowledgeWhenThingModelJsonMissing() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        when(repository.findByProductKey("pk-1")).thenReturn(List.of(
                KnowledgeChunk.builder()
                        .chunkId("chunk-1")
                        .productKey("pk-1")
                        .chunkType("PROPERTY")
                        .title("temperature")
                        .content("temperature sensor")
                        .build()
        ));
        when(repository.findDocs()).thenReturn(List.of());
        KnowledgeSearchServiceImpl service = new KnowledgeSearchServiceImpl(repository, new ObjectMapper());

        AiKnowledgeSearchRequest request = new AiKnowledgeSearchRequest();
        request.setProductKey("pk-1");
        request.setSceneType("OFFLINE_FLAP");
        request.setQuery("temperature");
        request.setTopK(3);

        AiKnowledgeSearchResponse response = service.search(request);

        assertEquals("pk-1", response.getProductKey());
        assertEquals(1, response.getChunks().size());
        assertEquals("chunk-1", response.getChunks().get(0).getChunkId());
        verify(repository, never()).save(eq("pk-1"), anyList());
    }

    @Test
    void shouldBuildAndCacheProductKnowledgeWhenThingModelProvided() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        when(repository.findByProductKey("pk-2")).thenReturn(List.of());
        when(repository.findDocs()).thenReturn(List.of());
        KnowledgeSearchServiceImpl service = new KnowledgeSearchServiceImpl(repository, new ObjectMapper());

        AiKnowledgeSearchRequest request = new AiKnowledgeSearchRequest();
        request.setProductKey("pk-2");
        request.setSceneType("OFFLINE_FLAP");
        request.setQuery("temperature");
        request.setThingModelJson("""
                {"properties":[{"identifier":"temp","name":"temperature","desc":"sensor"}]}
                """);
        request.setTopK(3);

        AiKnowledgeSearchResponse response = service.search(request);

        assertFalse(response.getChunks().isEmpty());
        verify(repository).save(eq("pk-2"), anyList());
    }
}
