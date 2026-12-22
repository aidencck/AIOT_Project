package com.aiot.data.knowledge.controller;

import com.aiot.common.api.Result;
import com.aiot.common.api.ResultCode;
import com.aiot.common.dto.ai.AiKnowledgeImportRequest;
import com.aiot.common.dto.ai.AiKnowledgeImportResponse;
import com.aiot.common.dto.ai.AiKnowledgeRegistryResponse;
import com.aiot.common.dto.ai.AiKnowledgeRebuildRequest;
import com.aiot.common.dto.ai.AiKnowledgeRebuildResponse;
import com.aiot.common.dto.ai.AiKnowledgeSearchRequest;
import com.aiot.common.dto.ai.AiKnowledgeSearchResponse;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.security.InternalTokenUtils;
import com.aiot.data.knowledge.service.KnowledgeSearchService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/internal/knowledge")
public class InternalKnowledgeController {

    private final KnowledgeSearchService knowledgeSearchService;
    private final String internalToken;

    public InternalKnowledgeController(
            KnowledgeSearchService knowledgeSearchService,
            @Value("${aiot.internal.token:}") String internalToken) {
        this.knowledgeSearchService = knowledgeSearchService;
        this.internalToken = internalToken;
    }

    @PostMapping("/search")
    public Result<AiKnowledgeSearchResponse> search(
            @Valid @RequestBody AiKnowledgeSearchRequest request,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternalToken(token);
        return Result.success(knowledgeSearchService.search(request));
    }

    @PostMapping("/rebuild")
    public Result<AiKnowledgeRebuildResponse> rebuild(
            @Valid @RequestBody AiKnowledgeRebuildRequest request,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternalToken(token);
        return Result.success(knowledgeSearchService.rebuild(request));
    }

    @PostMapping("/import-docs")
    public Result<AiKnowledgeImportResponse> importDocs(
            @RequestBody(required = false) AiKnowledgeImportRequest request,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternalToken(token);
        return Result.success(knowledgeSearchService.importDocs(request));
    }

    @GetMapping("/registry")
    public Result<AiKnowledgeRegistryResponse> getRegistry(
            @RequestParam(defaultValue = "docs") String source,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternalToken(token);
        return Result.success(knowledgeSearchService.getRegistry(source));
    }

    private void verifyInternalToken(String token) {
        if (!StringUtils.hasText(internalToken)) {
            throw new BusinessException(ResultCode.FAILED, "服务内部令牌未配置");
        }
        if (!InternalTokenUtils.matches(internalToken, token)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "非法内部调用");
        }
    }
}
