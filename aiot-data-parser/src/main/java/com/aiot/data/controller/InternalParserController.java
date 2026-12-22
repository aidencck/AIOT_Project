package com.aiot.data.controller;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.security.InternalTokenUtils;
import com.aiot.data.dto.ParserIngressRequest;
import com.aiot.data.dto.ParserPublishResponse;
import com.aiot.data.service.DataParserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/internal/parser")
public class InternalParserController {

    private final DataParserService dataParserService;
    private final String internalToken;

    public InternalParserController(
            DataParserService dataParserService,
            @Value("${aiot.internal.token:}") String internalToken) {
        this.dataParserService = dataParserService;
        this.internalToken = internalToken;
    }

    @PostMapping("/messages")
    public ParserPublishResponse parseAndPublish(
            @RequestBody ParserIngressRequest request,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verifyInternalToken(token);
        return dataParserService.parseAndPublish(request);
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
