package com.aiot.data.knowledge.controller;

import com.aiot.common.api.Result;
import com.aiot.common.dto.ai.AiKnowledgeImportRequest;
import com.aiot.common.dto.ai.AiKnowledgeImportResponse;
import com.aiot.common.dto.ai.AiKnowledgeRegistryResponse;
import com.aiot.common.dto.ai.AiKnowledgeRebuildRequest;
import com.aiot.common.dto.ai.AiKnowledgeRebuildResponse;
import com.aiot.common.dto.ai.AiKnowledgeSearchRequest;
import com.aiot.common.dto.ai.AiKnowledgeSearchResponse;
import com.aiot.data.knowledge.service.KnowledgeSearchService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 知识库内部接口。
 *
 * <p>路径 {@code /api/v1/internal/knowledge/**} 由统一拦截器
 * {@code com.aiot.data.config.AuthInterceptor}（复用 aiot-common 内部鉴权唯一实现）保护，
 * 控制器不再做方法级 token 校验。</p>
 */
@Hidden
@RestController
@RequestMapping("/api/v1/internal/knowledge")
public class InternalKnowledgeController {

    private final KnowledgeSearchService knowledgeSearchService;

    public InternalKnowledgeController(KnowledgeSearchService knowledgeSearchService) {
        this.knowledgeSearchService = knowledgeSearchService;
    }

    @PostMapping("/search")
    public Result<AiKnowledgeSearchResponse> search(@Valid @RequestBody AiKnowledgeSearchRequest request) {
        return Result.success(knowledgeSearchService.search(request));
    }

    @PostMapping("/rebuild")
    public Result<AiKnowledgeRebuildResponse> rebuild(@Valid @RequestBody AiKnowledgeRebuildRequest request) {
        return Result.success(knowledgeSearchService.rebuild(request));
    }

    @PostMapping("/import-docs")
    public Result<AiKnowledgeImportResponse> importDocs(@RequestBody(required = false) AiKnowledgeImportRequest request) {
        return Result.success(knowledgeSearchService.importDocs(request));
    }

    @GetMapping("/registry")
    public Result<AiKnowledgeRegistryResponse> getRegistry(@RequestParam(defaultValue = "docs") String source) {
        return Result.success(knowledgeSearchService.getRegistry(source));
    }
}
