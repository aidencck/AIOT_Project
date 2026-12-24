package com.aiot.data.knowledge.repository;

import com.aiot.common.dto.ai.AiKnowledgeRegistryResponse;
import com.aiot.data.knowledge.model.KnowledgeChunk;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KnowledgeChunkRepositoryTest {

    private static final String CHUNK_KEY = "aiot:ai:knowledge:chunks:pk-1";
    private static final String DOC_KEY = "aiot:ai:knowledge:docs";
    private static final String DOC_META_KEY = "aiot:ai:knowledge:docs:meta";
    private static final String DOC_REGISTRY_KEY = "aiot:ai:knowledge:docs:registry";

    @SuppressWarnings("unchecked")
    private final RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
    private final ObjectMapper objectMapper = new ObjectMapper();

    private KnowledgeChunkRepository repository;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        repository = new KnowledgeChunkRepository(redisTemplate, objectMapper);
    }

    private KnowledgeChunk chunk(String id) {
        return KnowledgeChunk.builder()
                .chunkId(id)
                .productKey("pk-1")
                .chunkType("PROPERTY")
                .title("temperature")
                .content("temperature sensor")
                .build();
    }

    @Test
    void shouldSaveProductChunksAsJsonList() {
        repository.save("pk-1", List.of(chunk("chunk-1")));

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(valueOperations).set(eq(CHUNK_KEY), captor.capture());
        assertThat(String.valueOf(captor.getValue())).contains("chunk-1").contains("temperature");
    }

    @Test
    void shouldSaveDocsChunksAsJsonList() {
        repository.saveDocs(List.of(chunk("chunk-doc")));

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(valueOperations).set(eq(DOC_KEY), captor.capture());
        assertThat(String.valueOf(captor.getValue())).contains("chunk-doc");
    }

    @Test
    void shouldSaveDocsMetaAsRawString() {
        repository.saveDocsMeta("{\"sourceVersion\":\"abc\"}");

        verify(valueOperations).set(DOC_META_KEY, "{\"sourceVersion\":\"abc\"}");
    }

    @Test
    void shouldSaveDocsRegistryAsJson() {
        AiKnowledgeRegistryResponse registry = AiKnowledgeRegistryResponse.builder()
                .source("docs")
                .sourceVersion("v1")
                .importedFileCount(2)
                .importedChunkCount(3)
                .items(List.of())
                .build();

        repository.saveDocsRegistry(registry);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(valueOperations).set(eq(DOC_REGISTRY_KEY), captor.capture());
        assertThat(String.valueOf(captor.getValue())).contains("\"v1\"");
    }

    @Test
    void shouldReturnEmptyWhenProductKeyBlank() {
        assertThat(repository.findByProductKey(" ")).isEmpty();
        verify(valueOperations, never()).get(anyString());
    }

    @Test
    void shouldReturnEmptyWhenStoredPayloadNotString() {
        when(valueOperations.get(CHUNK_KEY)).thenReturn(42);

        assertThat(repository.findByProductKey("pk-1")).isEmpty();
    }

    @Test
    void shouldReturnEmptyWhenStoredPayloadNull() {
        when(valueOperations.get(CHUNK_KEY)).thenReturn(null);

        assertThat(repository.findByProductKey("pk-1")).isEmpty();
    }

    @Test
    void shouldReturnParsedChunksWhenStoredJsonValid() throws Exception {
        when(valueOperations.get(CHUNK_KEY)).thenReturn(objectMapper.writeValueAsString(List.of(chunk("chunk-9"))));

        List<KnowledgeChunk> chunks = repository.findByProductKey("pk-1");

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).getChunkId()).isEqualTo("chunk-9");
    }

    @Test
    void shouldReturnEmptyWhenStoredJsonIsNullLiteral() {
        when(valueOperations.get(CHUNK_KEY)).thenReturn("null");

        assertThat(repository.findByProductKey("pk-1")).isEmpty();
    }

    @Test
    void shouldReturnEmptyWhenStoredJsonInvalid() {
        when(valueOperations.get(CHUNK_KEY)).thenReturn("not-json");

        assertThat(repository.findByProductKey("pk-1")).isEmpty();
    }

    @Test
    void shouldFindDocsWhenStoredJsonValid() throws Exception {
        when(valueOperations.get(DOC_KEY)).thenReturn(objectMapper.writeValueAsString(List.of(chunk("doc-1"))));

        assertThat(repository.findDocs()).hasSize(1);
    }

    @Test
    void shouldReturnEmptyDocsWhenPayloadNotString() {
        when(valueOperations.get(DOC_KEY)).thenReturn(99);

        assertThat(repository.findDocs()).isEmpty();
    }

    @Test
    void shouldReturnEmptyDocsWhenPayloadBlankString() {
        when(valueOperations.get(DOC_KEY)).thenReturn("  ");

        assertThat(repository.findDocs()).isEmpty();
    }

    @Test
    void shouldReturnEmptyDocsWhenPayloadInvalid() {
        when(valueOperations.get(DOC_KEY)).thenReturn("{bad");

        assertThat(repository.findDocs()).isEmpty();
    }

    @Test
    void shouldFindDocsRegistryWhenStoredJsonValid() throws Exception {
        AiKnowledgeRegistryResponse registry = AiKnowledgeRegistryResponse.builder()
                .source("docs")
                .sourceVersion("v2")
                .importedFileCount(1)
                .importedChunkCount(1)
                .build();
        when(valueOperations.get(DOC_REGISTRY_KEY)).thenReturn(objectMapper.writeValueAsString(registry));

        AiKnowledgeRegistryResponse found = repository.findDocsRegistry();

        assertThat(found).isNotNull();
        assertThat(found.getSourceVersion()).isEqualTo("v2");
    }

    @Test
    void shouldReturnNullRegistryWhenPayloadMissing() {
        when(valueOperations.get(DOC_REGISTRY_KEY)).thenReturn(null);

        assertThat(repository.findDocsRegistry()).isNull();
    }

    @Test
    void shouldReturnNullRegistryWhenPayloadInvalid() {
        when(valueOperations.get(DOC_REGISTRY_KEY)).thenReturn("oops");

        assertThat(repository.findDocsRegistry()).isNull();
    }

    @Test
    void shouldReturnNullRegistryWhenStoredJsonNullLiteral() {
        when(valueOperations.get(DOC_REGISTRY_KEY)).thenReturn("null");

        assertThat(repository.findDocsRegistry()).isNull();
    }
}
