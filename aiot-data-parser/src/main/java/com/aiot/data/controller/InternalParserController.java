package com.aiot.data.controller;

import com.aiot.data.dto.ParserIngressRequest;
import com.aiot.data.dto.ParserPublishResponse;
import com.aiot.data.service.DataParserService;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据解析内部接口。
 *
 * <p>路径 {@code /api/v1/internal/parser/**} 由统一拦截器
 * {@code com.aiot.data.config.AuthInterceptor}（复用 aiot-common 内部鉴权唯一实现）保护，
 * 控制器不再做方法级 token 校验。</p>
 */
@Hidden
@RestController
@RequestMapping("/api/v1/internal/parser")
public class InternalParserController {

    private final DataParserService dataParserService;

    public InternalParserController(DataParserService dataParserService) {
        this.dataParserService = dataParserService;
    }

    @PostMapping("/messages")
    public ParserPublishResponse parseAndPublish(@RequestBody ParserIngressRequest request) {
        return dataParserService.parseAndPublish(request);
    }
}
