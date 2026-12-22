package com.aiot.data.knowledge.service.impl;

import com.aiot.common.dto.ai.AiKnowledgeChunkItem;
import com.aiot.common.dto.ai.AiKnowledgeImportRequest;
import com.aiot.common.dto.ai.AiKnowledgeImportResponse;
import com.aiot.common.dto.ai.AiKnowledgeRegistryResponse;
import com.aiot.common.dto.ai.AiKnowledgeRebuildRequest;
import com.aiot.common.dto.ai.AiKnowledgeRebuildResponse;
import com.aiot.common.dto.ai.AiKnowledgeSearchRequest;
import com.aiot.common.dto.ai.AiKnowledgeSearchResponse;
import com.aiot.common.dto.ai.AiKnowledgeSourceItem;
import com.aiot.data.knowledge.model.KnowledgeChunk;
import com.aiot.data.knowledge.repository.KnowledgeChunkRepository;
import com.aiot.data.knowledge.service.KnowledgeSearchService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class KnowledgeSearchServiceImpl implements KnowledgeSearchService {

    private static final List<String> DEFAULT_DOC_PATHS = List.of(
            "docs/wiki/current-architecture.md",
            "docs/wiki/architecture-learning-map.md",
            "docs/wiki/testing-and-troubleshooting.md",
            "docs/wiki/environment-and-config.md",
            "docs/runbooks/single-service-rollback.md",
            "docs/runbooks/api-availability-incident.md",
            "docs/runbooks/auth-service-incident.md",
            "docs/runbooks/event-pipeline-incident.md"
    );

    private final KnowledgeChunkRepository knowledgeChunkRepository;
    private final ObjectMapper objectMapper;

    public KnowledgeSearchServiceImpl(KnowledgeChunkRepository knowledgeChunkRepository, ObjectMapper objectMapper) {
        this.knowledgeChunkRepository = knowledgeChunkRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    public AiKnowledgeSearchResponse search(AiKnowledgeSearchRequest request) {
        String productKey = request.getProductKey();
        List<KnowledgeChunk> chunks = resolvePrimaryChunks(request);
        chunks = mergeChunks(chunks, knowledgeChunkRepository.findDocs());
        String query = buildQuery(request);
        List<AiKnowledgeChunkItem> result = chunks.stream()
                .map(chunk -> toChunkItem(chunk, score(chunk, query)))
                .filter(item -> item.getScore() > 0D)
                .sorted(Comparator.comparingDouble(AiKnowledgeChunkItem::getScore).reversed())
                .limit(resolveTopK(request.getTopK()))
                .collect(Collectors.toList());
        if (result.isEmpty()) {
            result = chunks.stream()
                    .limit(resolveTopK(request.getTopK()))
                    .map(chunk -> toChunkItem(chunk, 0.1D))
                    .collect(Collectors.toList());
        }
        return AiKnowledgeSearchResponse.builder()
                .productKey(productKey)
                .sceneType(request.getSceneType())
                .chunks(result)
                .build();
    }

    @Override
    public AiKnowledgeRebuildResponse rebuild(AiKnowledgeRebuildRequest request) {
        List<KnowledgeChunk> chunks = buildChunks(request.getProductKey(), request.getThingModelJson());
        if (StringUtils.hasText(request.getProductKey())) {
            knowledgeChunkRepository.save(request.getProductKey(), chunks);
        }
        return AiKnowledgeRebuildResponse.builder()
                .productKey(request.getProductKey())
                .chunkCount(chunks.size())
                .rebuilt(Boolean.TRUE)
                .build();
    }

    @Override
    public AiKnowledgeImportResponse importDocs(AiKnowledgeImportRequest request) {
        List<String> paths = request == null || request.getFilePaths() == null || request.getFilePaths().isEmpty()
                ? DEFAULT_DOC_PATHS
                : request.getFilePaths();
        String source = normalizeSource(request == null ? null : request.getSource());
        AiKnowledgeRegistryResponse existingRegistry = knowledgeChunkRepository.findDocsRegistry();
        Map<String, AiKnowledgeSourceItem> existingItems = toRegistryMap(existingRegistry);
        List<KnowledgeChunk> chunks = new ArrayList<>();
        List<AiKnowledgeSourceItem> registryItems = new ArrayList<>();
        StringBuilder versionBuilder = new StringBuilder();
        int importedFiles = 0;
        boolean hasChanged = false;
        for (String relativePath : paths) {
            Path path = resolveExistingPath(relativePath);
            if (!Files.exists(path) || Files.isDirectory(path)) {
                continue;
            }
            try {
                String content = Files.readString(path, StandardCharsets.UTF_8);
                String contentHash = sha256(content);
                List<KnowledgeChunk> fileChunks = chunkDocument(relativePath, content);
                AiKnowledgeSourceItem existingItem = existingItems.get(relativePath);
                boolean changed = existingItem == null || !contentHash.equals(existingItem.getContentHash());
                hasChanged = hasChanged || changed;
                chunks.addAll(fileChunks);
                registryItems.add(AiKnowledgeSourceItem.builder()
                        .filePath(relativePath)
                        .sourceType("DOC")
                        .contentHash(contentHash)
                        .importedAt(System.currentTimeMillis())
                        .chunkCount(fileChunks.size())
                        .changed(changed)
                        .build());
                versionBuilder.append(relativePath).append(':').append(contentHash).append(';');
                importedFiles++;
            } catch (IOException ignored) {
                // Ignore invalid files for the M0 importer.
            }
        }
        String sourceVersion = sha256(versionBuilder.toString());
        AiKnowledgeRegistryResponse registry = AiKnowledgeRegistryResponse.builder()
                .source(source)
                .sourceVersion(sourceVersion)
                .importedFileCount(importedFiles)
                .importedChunkCount(chunks.size())
                .items(registryItems)
                .build();
        boolean shouldRefreshDocs = hasChanged
                || existingRegistry == null
                || existingRegistry.getImportedFileCount() == null
                || !existingRegistry.getImportedFileCount().equals(importedFiles)
                || existingRegistry.getImportedChunkCount() == null
                || !existingRegistry.getImportedChunkCount().equals(chunks.size())
                || !sourceVersion.equals(existingRegistry.getSourceVersion());
        if (shouldRefreshDocs) {
            knowledgeChunkRepository.saveDocs(chunks);
        }
        knowledgeChunkRepository.saveDocsMeta(toMetaJson(registry));
        knowledgeChunkRepository.saveDocsRegistry(registry);
        return AiKnowledgeImportResponse.builder()
                .importedFileCount(importedFiles)
                .importedChunkCount(chunks.size())
                .source(source)
                .sourceVersion(sourceVersion)
                .build();
    }

    @Override
    public AiKnowledgeRegistryResponse getRegistry(String source) {
        if (!"docs".equalsIgnoreCase(normalizeSource(source))) {
            return emptyRegistry(source);
        }
        AiKnowledgeRegistryResponse registry = knowledgeChunkRepository.findDocsRegistry();
        return registry == null ? emptyRegistry(source) : registry;
    }

    private List<KnowledgeChunk> buildChunks(String productKey, String thingModelJson) {
        if (!StringUtils.hasText(thingModelJson)) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(thingModelJson);
            List<KnowledgeChunk> chunks = new ArrayList<>();
            chunks.addAll(extractArray(productKey, "PROPERTY", root.path("properties")));
            chunks.addAll(extractArray(productKey, "EVENT", root.path("events")));
            chunks.addAll(extractArray(productKey, "SERVICE", root.path("services")));
            if (chunks.isEmpty()) {
                chunks.add(KnowledgeChunk.builder()
                        .chunkId(UUID.randomUUID().toString())
                        .productKey(productKey)
                        .chunkType("THING_MODEL")
                        .title("thingModel")
                        .content(thingModelJson)
                        .build());
            }
            return chunks;
        } catch (Exception ex) {
            return List.of(
                    KnowledgeChunk.builder()
                            .chunkId(UUID.randomUUID().toString())
                            .productKey(productKey)
                            .chunkType("THING_MODEL")
                            .title("thingModel")
                            .content(thingModelJson)
                            .build()
            );
        }
    }

    private List<KnowledgeChunk> chunkDocument(String sourcePath, String content) {
        if (!StringUtils.hasText(content)) {
            return List.of();
        }
        List<KnowledgeChunk> chunks = new ArrayList<>();
        String[] pieces = content.split("(?m)^##\\s+|(?m)^###\\s+");
        if (pieces.length <= 1) {
            chunks.add(buildDocChunk(sourcePath, content));
            return chunks;
        }
        for (String piece : pieces) {
            if (!StringUtils.hasText(piece)) {
                continue;
            }
            chunks.add(buildDocChunk(sourcePath, piece.trim()));
        }
        return chunks;
    }

    private KnowledgeChunk buildDocChunk(String sourcePath, String content) {
        String normalized = content.replace('\n', ' ').trim();
        String title = normalized.length() > 60 ? normalized.substring(0, 60) : normalized;
        return KnowledgeChunk.builder()
                .chunkId(UUID.randomUUID().toString())
                .productKey("__docs__")
                .chunkType("DOC")
                .title(sourcePath)
                .content(title + " :: " + normalized)
                .build();
    }

    private List<KnowledgeChunk> extractArray(String productKey, String chunkType, JsonNode arrayNode) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return List.of();
        }
        List<KnowledgeChunk> chunks = new ArrayList<>();
        for (JsonNode node : arrayNode) {
            String identifier = firstText(node, "identifier", "code", "name", "id");
            String name = firstText(node, "name", "identifier", "code", "id");
            String desc = firstText(node, "desc", "description", "name");
            chunks.add(KnowledgeChunk.builder()
                    .chunkId(UUID.randomUUID().toString())
                    .productKey(productKey)
                    .chunkType(chunkType)
                    .title(name)
                    .content("identifier=" + identifier + ", name=" + name + ", description=" + desc + ", raw=" + node.toString())
                    .build());
        }
        return chunks;
    }

    private String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode valueNode = node.path(field);
            if (!valueNode.isMissingNode() && !valueNode.isNull() && StringUtils.hasText(valueNode.asText())) {
                return valueNode.asText();
            }
        }
        return "";
    }

    private AiKnowledgeChunkItem toChunkItem(KnowledgeChunk chunk, double score) {
        return AiKnowledgeChunkItem.builder()
                .chunkId(chunk.getChunkId())
                .productKey(chunk.getProductKey())
                .chunkType(chunk.getChunkType())
                .title(chunk.getTitle())
                .content(chunk.getContent())
                .score(score)
                .build();
    }

    private double score(KnowledgeChunk chunk, String query) {
        if (!StringUtils.hasText(query)) {
            return 0D;
        }
        String normalized = query.toLowerCase(Locale.ROOT);
        double score = 0D;
        if (StringUtils.hasText(chunk.getTitle()) && normalized.contains(chunk.getTitle().toLowerCase(Locale.ROOT))) {
            score += 1.5D;
        }
        if (StringUtils.hasText(chunk.getChunkType()) && normalized.contains(chunk.getChunkType().toLowerCase(Locale.ROOT))) {
            score += 1D;
        }
        if (StringUtils.hasText(chunk.getContent())) {
            String content = chunk.getContent().toLowerCase(Locale.ROOT);
            for (String token : normalized.split("[\\s,;，；]+")) {
                if (StringUtils.hasText(token) && content.contains(token)) {
                    score += 0.3D;
                }
            }
        }
        return score;
    }

    private String buildQuery(AiKnowledgeSearchRequest request) {
        StringBuilder builder = new StringBuilder();
        if (StringUtils.hasText(request.getSceneType())) {
            builder.append(request.getSceneType()).append(' ');
        }
        if (StringUtils.hasText(request.getQuery())) {
            builder.append(request.getQuery());
        }
        return builder.toString().trim();
    }

    private int resolveTopK(Integer topK) {
        if (topK == null || topK < 1) {
            return 3;
        }
        return Math.min(topK, 10);
    }

    private List<KnowledgeChunk> mergeChunks(List<KnowledgeChunk> primary, List<KnowledgeChunk> docs) {
        List<KnowledgeChunk> merged = new ArrayList<>(primary);
        merged.addAll(docs);
        return merged;
    }

    private List<KnowledgeChunk> resolvePrimaryChunks(AiKnowledgeSearchRequest request) {
        String productKey = request.getProductKey();
        List<KnowledgeChunk> chunks = knowledgeChunkRepository.findByProductKey(productKey);
        if (!chunks.isEmpty()) {
            return chunks;
        }
        if (!StringUtils.hasText(request.getThingModelJson())) {
            return List.of();
        }
        chunks = buildChunks(productKey, request.getThingModelJson());
        if (StringUtils.hasText(productKey) && !chunks.isEmpty()) {
            knowledgeChunkRepository.save(productKey, chunks);
        }
        return chunks;
    }

    private Map<String, AiKnowledgeSourceItem> toRegistryMap(AiKnowledgeRegistryResponse registry) {
        if (registry == null || registry.getItems() == null || registry.getItems().isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, AiKnowledgeSourceItem> items = new LinkedHashMap<>();
        for (AiKnowledgeSourceItem item : registry.getItems()) {
            if (item != null && StringUtils.hasText(item.getFilePath())) {
                items.put(item.getFilePath(), item);
            }
        }
        return items;
    }

    private AiKnowledgeRegistryResponse emptyRegistry(String source) {
        return AiKnowledgeRegistryResponse.builder()
                .source(normalizeSource(source))
                .sourceVersion("")
                .importedFileCount(0)
                .importedChunkCount(0)
                .items(List.of())
                .build();
    }

    private String normalizeSource(String source) {
        return StringUtils.hasText(source) ? source.trim() : "docs";
    }

    private String toMetaJson(AiKnowledgeRegistryResponse registry) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "source", registry.getSource(),
                    "sourceVersion", registry.getSourceVersion(),
                    "importedFiles", registry.getImportedFileCount(),
                    "importedChunks", registry.getImportedChunkCount()
            ));
        } catch (Exception ex) {
            return "{\"sourceVersion\":\"" + registry.getSourceVersion()
                    + "\",\"importedFiles\":" + registry.getImportedFileCount()
                    + ",\"importedChunks\":" + registry.getImportedChunkCount() + "}";
        }
    }

    private Path resolveExistingPath(String relativePath) {
        Path path = Path.of(relativePath);
        if (path.isAbsolute()) {
            return path;
        }
        Path current = Path.of(System.getProperty("user.dir"));
        for (int i = 0; i < 4; i++) {
            Path candidate = current.resolve(relativePath);
            if (Files.exists(candidate)) {
                return candidate;
            }
            if (current.getParent() == null) {
                break;
            }
            current = current.getParent();
        }
        return Path.of(System.getProperty("user.dir")).resolve(relativePath);
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte item : hash) {
                builder.append(String.format("%02x", item));
            }
            return builder.toString();
        } catch (Exception ex) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
