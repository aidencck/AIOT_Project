package com.aiot.data.knowledge.service;

import com.aiot.common.dto.ai.AiKnowledgeImportRequest;
import com.aiot.common.dto.ai.AiKnowledgeImportResponse;
import com.aiot.common.dto.ai.AiKnowledgeRegistryResponse;
import com.aiot.common.dto.ai.AiKnowledgeRebuildRequest;
import com.aiot.common.dto.ai.AiKnowledgeRebuildResponse;
import com.aiot.common.dto.ai.AiKnowledgeSearchRequest;
import com.aiot.common.dto.ai.AiKnowledgeSearchResponse;

public interface KnowledgeSearchService {
    AiKnowledgeSearchResponse search(AiKnowledgeSearchRequest request);

    AiKnowledgeRebuildResponse rebuild(AiKnowledgeRebuildRequest request);

    AiKnowledgeImportResponse importDocs(AiKnowledgeImportRequest request);

    AiKnowledgeRegistryResponse getRegistry(String source);
}
