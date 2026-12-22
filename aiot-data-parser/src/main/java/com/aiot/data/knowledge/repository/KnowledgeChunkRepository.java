package com.aiot.data.knowledge.repository;

import com.aiot.common.dto.ai.AiKnowledgeRegistryResponse;
import com.aiot.data.knowledge.model.KnowledgeChunk;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Repository
public class KnowledgeChunkRepository {

    private static final String KEY_PREFIX = "aiot:ai:knowledge:chunks:";
    private static final String DOC_KEY = "aiot:ai:knowledge:docs";
    private static final String DOC_META_KEY = "aiot:ai:knowledge:docs:meta";
    private static final String DOC_REGISTRY_KEY = "aiot:ai:knowledge:docs:registry";

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    public KnowledgeChunkRepository(RedisTemplate<String, Object> redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public void save(String productKey, List<KnowledgeChunk> chunks) {
        redisTemplate.opsForValue().set(buildKey(productKey), toJson(chunks));
    }

    public void saveDocs(List<KnowledgeChunk> chunks) {
        redisTemplate.opsForValue().set(DOC_KEY, toJson(chunks));
    }

    public void saveDocsMeta(String metaJson) {
        redisTemplate.opsForValue().set(DOC_META_KEY, metaJson);
    }

    public void saveDocsRegistry(AiKnowledgeRegistryResponse registry) {
        redisTemplate.opsForValue().set(DOC_REGISTRY_KEY, toJson(registry));
    }

    public List<KnowledgeChunk> findByProductKey(String productKey) {
        if (!StringUtils.hasText(productKey)) {
            return Collections.emptyList();
        }
        Object payload = redisTemplate.opsForValue().get(buildKey(productKey));
        if (!(payload instanceof String json) || !StringUtils.hasText(json)) {
            return Collections.emptyList();
        }
        try {
            List<KnowledgeChunk> chunks = objectMapper.readValue(json, new TypeReference<List<KnowledgeChunk>>() {
            });
            return chunks == null ? Collections.emptyList() : chunks;
        } catch (Exception ex) {
            return Collections.emptyList();
        }
    }

    public List<KnowledgeChunk> findDocs() {
        Object payload = redisTemplate.opsForValue().get(DOC_KEY);
        return readValue(payload, new TypeReference<List<KnowledgeChunk>>() {
        }, Collections.emptyList());
    }

    public AiKnowledgeRegistryResponse findDocsRegistry() {
        Object payload = redisTemplate.opsForValue().get(DOC_REGISTRY_KEY);
        return readValue(payload, new TypeReference<AiKnowledgeRegistryResponse>() {
        }, null);
    }

    private String buildKey(String productKey) {
        return KEY_PREFIX + productKey;
    }

    private <T> T readValue(Object payload, TypeReference<T> typeReference, T defaultValue) {
        if (!(payload instanceof String json) || !StringUtils.hasText(json)) {
            return defaultValue;
        }
        try {
            T value = objectMapper.readValue(json, typeReference);
            return value == null ? defaultValue : value;
        } catch (Exception ex) {
            return defaultValue;
        }
    }

    private String toJson(Object value) {
        try {
            if (value instanceof List<?> list) {
                return objectMapper.writeValueAsString(new ArrayList<>(list));
            }
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize knowledge payload", ex);
        }
    }
}
