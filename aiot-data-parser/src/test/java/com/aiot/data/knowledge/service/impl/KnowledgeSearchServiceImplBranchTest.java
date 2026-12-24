package com.aiot.data.knowledge.service.impl;

import com.aiot.common.dto.ai.AiKnowledgeImportRequest;
import com.aiot.common.dto.ai.AiKnowledgeImportResponse;
import com.aiot.common.dto.ai.AiKnowledgeRebuildRequest;
import com.aiot.common.dto.ai.AiKnowledgeRebuildResponse;
import com.aiot.common.dto.ai.AiKnowledgeRegistryResponse;
import com.aiot.common.dto.ai.AiKnowledgeSearchRequest;
import com.aiot.common.dto.ai.AiKnowledgeSearchResponse;
import com.aiot.common.dto.ai.AiKnowledgeSourceItem;
import com.aiot.data.knowledge.model.KnowledgeChunk;
import com.aiot.data.knowledge.repository.KnowledgeChunkRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KnowledgeSearchServiceImplBranchTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private KnowledgeSearchServiceImpl service(KnowledgeChunkRepository repository) {
        return new KnowledgeSearchServiceImpl(repository, objectMapper);
    }

    private KnowledgeChunk chunk(String id, String type, String title, String content) {
        return KnowledgeChunk.builder()
                .chunkId(id)
                .productKey("pk")
                .chunkType(type)
                .title(title)
                .content(content)
                .build();
    }

    @Test
    void shouldFallbackToDefaultScoresWhenNoMatch() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        when(repository.findByProductKey("pk-x")).thenReturn(List.of(chunk("c1", "PROPERTY", "temperature", "abc")));
        when(repository.findDocs()).thenReturn(List.of());
        AiKnowledgeSearchRequest request = new AiKnowledgeSearchRequest();
        request.setProductKey("pk-x");
        request.setQuery("zzz-nomatch");

        AiKnowledgeSearchResponse response = service(repository).search(request);

        assertThat(response.getChunks()).hasSize(1);
        assertThat(response.getChunks().get(0).getScore()).isEqualTo(0.1D);
    }

    @Test
    void shouldScoreAndClampTopK() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        when(repository.findByProductKey("pk-y"))
                .thenReturn(List.of(chunk("c1", "PROPERTY", "temperature", "temperature sensor reading")));
        when(repository.findDocs()).thenReturn(List.of());
        AiKnowledgeSearchRequest request = new AiKnowledgeSearchRequest();
        request.setProductKey("pk-y");
        request.setSceneType("OFFLINE_FLAP");
        request.setQuery("temperature property");
        request.setTopK(50);

        AiKnowledgeSearchResponse response = service(repository).search(request);

        assertThat(response.getSceneType()).isEqualTo("OFFLINE_FLAP");
        assertThat(response.getChunks()).hasSize(1);
        assertThat(response.getChunks().get(0).getScore()).isGreaterThan(0D);
    }

    @Test
    void shouldFallbackWhenQueryBlank() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        when(repository.findByProductKey("pk-z")).thenReturn(List.of());
        when(repository.findDocs())
                .thenReturn(List.of(chunk("d1", "DOC", "page.md", "doc-content")));
        AiKnowledgeSearchRequest request = new AiKnowledgeSearchRequest();
        request.setProductKey("pk-z");

        AiKnowledgeSearchResponse response = service(repository).search(request);

        assertThat(response.getChunks()).hasSize(1);
        assertThat(response.getChunks().get(0).getScore()).isEqualTo(0.1D);
    }

    @Test
    void shouldUseDefaultTopKWhenNegativeAndCacheBuiltChunks() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        when(repository.findByProductKey("pk-t")).thenReturn(List.of());
        when(repository.findDocs()).thenReturn(List.of());
        AiKnowledgeSearchRequest request = new AiKnowledgeSearchRequest();
        request.setProductKey("pk-t");
        request.setQuery("temperature");
        request.setTopK(0);
        request.setThingModelJson("{\"properties\":[{\"identifier\":\"temp\",\"name\":\"temperature\",\"desc\":\"sensor\"}]}");

        AiKnowledgeSearchResponse response = service(repository).search(request);

        assertThat(response.getChunks()).isNotEmpty();
        verify(repository).save(eq("pk-t"), anyList());
    }

    @Test
    void shouldRebuildAndPersistWhenProductKeyProvided() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        AiKnowledgeRebuildRequest request = new AiKnowledgeRebuildRequest();
        request.setProductKey("pk-r");
        request.setThingModelJson("{\"properties\":[{\"identifier\":\"p1\",\"name\":\"prop1\"}],"
                + "\"events\":[{\"identifier\":\"e1\"}],\"services\":[{\"identifier\":\"s1\"}]}");

        AiKnowledgeRebuildResponse response = service(repository).rebuild(request);

        assertThat(response.getRebuilt()).isTrue();
        assertThat(response.getChunkCount()).isEqualTo(3);
        verify(repository).save(eq("pk-r"), anyList());
    }

    @Test
    void shouldNotPersistWhenProductKeyBlankAndHandleInvalidJson() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        AiKnowledgeRebuildRequest request = new AiKnowledgeRebuildRequest();
        request.setProductKey(" ");
        request.setThingModelJson("[");

        AiKnowledgeRebuildResponse response = service(repository).rebuild(request);

        assertThat(response.getChunkCount()).isEqualTo(1);
        verify(repository, never()).save(anyString(), anyList());
    }

    @Test
    void shouldReturnZeroChunksWhenThingModelBlank() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        AiKnowledgeRebuildRequest request = new AiKnowledgeRebuildRequest();
        request.setProductKey("pk-b");
        request.setThingModelJson("");

        AiKnowledgeRebuildResponse response = service(repository).rebuild(request);

        assertThat(response.getChunkCount()).isEqualTo(0);
    }

    @Test
    void shouldCreateFallbackChunkWhenNoArrays() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        AiKnowledgeRebuildRequest request = new AiKnowledgeRebuildRequest();
        request.setProductKey("pk-f");
        request.setThingModelJson("{\"foo\":\"bar\"}");

        AiKnowledgeRebuildResponse response = service(repository).rebuild(request);

        assertThat(response.getChunkCount()).isEqualTo(1);
    }

    @Test
    void shouldImportDocsAndRefreshWhenNoExistingRegistry(@TempDir Path tempDir) throws Exception {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        when(repository.findDocsRegistry()).thenReturn(null);
        Path withHeadings = tempDir.resolve("a.md");
        Files.writeString(withHeadings, "# Title\n## One\nfoo\n## Two\nbar\n");
        Path plain = tempDir.resolve("b.md");
        Files.writeString(plain, "plain body");
        Path missing = tempDir.resolve("missing.md");
        AiKnowledgeImportRequest request = new AiKnowledgeImportRequest();
        request.setFilePaths(List.of(withHeadings.toString(), plain.toString(), missing.toString(), tempDir.toString()));

        AiKnowledgeImportResponse response = service(repository).importDocs(request);

        assertThat(response.getImportedFileCount()).isEqualTo(2);
        assertThat(response.getImportedChunkCount()).isGreaterThanOrEqualTo(3);
        assertThat(response.getSource()).isEqualTo("docs");
        verify(repository).saveDocs(anyList());
        verify(repository).saveDocsMeta(anyString());
        verify(repository).saveDocsRegistry(any());
    }

    @Test
    void shouldSkipRefreshWhenRegistryUnchanged(@TempDir Path tempDir) throws Exception {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        when(repository.findDocsRegistry()).thenReturn(null);
        Path file = tempDir.resolve("c.md");
        Files.writeString(file, "# T\n## A\nbody\n");
        AiKnowledgeImportRequest request = new AiKnowledgeImportRequest();
        request.setFilePaths(List.of(file.toString()));
        KnowledgeSearchServiceImpl service = service(repository);

        service.importDocs(request);
        ArgumentCaptor<AiKnowledgeRegistryResponse> registryCaptor =
                ArgumentCaptor.forClass(AiKnowledgeRegistryResponse.class);
        verify(repository).saveDocsRegistry(registryCaptor.capture());
        AiKnowledgeRegistryResponse first = registryCaptor.getValue();

        reset(repository);
        when(repository.findDocsRegistry()).thenReturn(first);
        service.importDocs(request);

        verify(repository, never()).saveDocs(anyList());
        verify(repository).saveDocsRegistry(any());
    }

    @Test
    void shouldUseDefaultDocsWhenRequestNull() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        when(repository.findDocsRegistry()).thenReturn(null);

        AiKnowledgeImportResponse response = service(repository).importDocs(null);

        assertThat(response.getSource()).isEqualTo("docs");
        verify(repository).saveDocsRegistry(any());
    }

    @Test
    void shouldUseDefaultDocsWhenFilePathsNull() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        when(repository.findDocsRegistry()).thenReturn(null);
        AiKnowledgeImportRequest request = new AiKnowledgeImportRequest();
        request.setSource("  docs  ");

        AiKnowledgeImportResponse response = service(repository).importDocs(request);

        assertThat(response.getSource()).isEqualTo("docs");
    }

    @Test
    void shouldTreatRegistryWithNullItemsAsEmptyMap(@TempDir Path tempDir) throws Exception {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        AiKnowledgeRegistryResponse existing = AiKnowledgeRegistryResponse.builder()
                .source("docs").sourceVersion("old").importedFileCount(99).importedChunkCount(99).items(null).build();
        when(repository.findDocsRegistry()).thenReturn(existing);
        Path file = tempDir.resolve("d.md");
        Files.writeString(file, "hello");
        AiKnowledgeImportRequest request = new AiKnowledgeImportRequest();
        request.setFilePaths(List.of(file.toString()));

        AiKnowledgeImportResponse response = service(repository).importDocs(request);

        assertThat(response.getImportedFileCount()).isEqualTo(1);
        verify(repository).saveDocs(anyList());
    }

    @Test
    void shouldTreatRegistryWithEmptyItemsAsEmptyMap(@TempDir Path tempDir) throws Exception {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        AiKnowledgeRegistryResponse existing = AiKnowledgeRegistryResponse.builder()
                .source("docs").sourceVersion("old").importedFileCount(0).importedChunkCount(0).items(List.of()).build();
        when(repository.findDocsRegistry()).thenReturn(existing);
        Path file = tempDir.resolve("e.md");
        Files.writeString(file, "world");
        AiKnowledgeImportRequest request = new AiKnowledgeImportRequest();
        request.setFilePaths(List.of(file.toString()));

        AiKnowledgeImportResponse response = service(repository).importDocs(request);

        assertThat(response.getImportedFileCount()).isEqualTo(1);
        verify(repository).saveDocs(anyList());
    }

    @Test
    void shouldIgnoreNullItemsAndBlankPathsInExistingRegistry(@TempDir Path tempDir) throws Exception {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        List<AiKnowledgeSourceItem> items = new ArrayList<>();
        items.add(null);
        items.add(AiKnowledgeSourceItem.builder().filePath(" ").contentHash("h").build());
        AiKnowledgeRegistryResponse existing = AiKnowledgeRegistryResponse.builder()
                .source("docs").sourceVersion("old").importedFileCount(0).importedChunkCount(0).items(items).build();
        when(repository.findDocsRegistry()).thenReturn(existing);
        Path file = tempDir.resolve("f.md");
        Files.writeString(file, "content");
        AiKnowledgeImportRequest request = new AiKnowledgeImportRequest();
        request.setFilePaths(List.of(file.toString()));

        AiKnowledgeImportResponse response = service(repository).importDocs(request);

        assertThat(response.getImportedFileCount()).isEqualTo(1);
    }

    @Test
    void shouldReturnRepoRegistryForDocsSource() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        AiKnowledgeRegistryResponse registry = AiKnowledgeRegistryResponse.builder()
                .source("docs").sourceVersion("v").importedFileCount(1).importedChunkCount(1).items(List.of()).build();
        when(repository.findDocsRegistry()).thenReturn(registry);

        assertThat(service(repository).getRegistry("DOCS")).isSameAs(registry);
    }

    @Test
    void shouldReturnEmptyRegistryForNonDocsSource() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);

        AiKnowledgeRegistryResponse response = service(repository).getRegistry("cases");

        assertThat(response.getSource()).isEqualTo("cases");
        assertThat(response.getImportedFileCount()).isEqualTo(0);
        verify(repository, never()).findDocsRegistry();
    }

    @Test
    void shouldReturnEmptyRegistryWhenRepoRegistryMissing() {
        KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
        when(repository.findDocsRegistry()).thenReturn(null);

        AiKnowledgeRegistryResponse response = service(repository).getRegistry(null);

        assertThat(response.getSource()).isEqualTo("docs");
        assertThat(response.getImportedFileCount()).isEqualTo(0);
    }
}
