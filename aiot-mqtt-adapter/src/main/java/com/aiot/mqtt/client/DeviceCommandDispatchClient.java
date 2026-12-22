package com.aiot.mqtt.client;

import com.aiot.common.api.Result;
import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.http.CrossServiceHttpExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Implements [T1] 指令下行回填客户端：下行成功后调用 aiot-device-service 内部接口回填 message_id。
 *
 * <p>内部接口约定 {@code /api/v1/internal/**} + 请求头 {@code X-Internal-Token}（令牌来自环境变量）。</p>
 */
@Slf4j
@Component
public class DeviceCommandDispatchClient {

    private final RestTemplate restTemplate;
    private final CrossServiceHttpExecutor crossServiceHttpExecutor;
    private final String deviceServiceBaseUrl;
    private final String internalToken;

    public DeviceCommandDispatchClient(
            RestTemplate restTemplate,
            CrossServiceHttpExecutor crossServiceHttpExecutor,
            @Value("${aiot.device-service.base-url:lb://aiot-device-service}") String deviceServiceBaseUrl,
            @Value("${aiot.internal.token:}") String internalToken) {
        this.restTemplate = restTemplate;
        this.crossServiceHttpExecutor = crossServiceHttpExecutor;
        this.deviceServiceBaseUrl = deviceServiceBaseUrl;
        this.internalToken = internalToken;
    }

    /**
     * 回填下行消息 ID。
     *
     * @param commandId 指令幂等键
     * @param messageId MQTT/EMQX 侧下行消息 ID
     */
    public void markDispatched(String commandId, String messageId) {
        if (!StringUtils.hasText(commandId) || !StringUtils.hasText(messageId)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "commandId 与 messageId 不能为空");
        }
        if (!StringUtils.hasText(internalToken)) {
            throw new BusinessException(ResultCode.FAILED, "服务内部令牌未配置");
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Internal-Token", internalToken);

        Map<String, Object> body = new HashMap<>();
        body.put("messageId", messageId);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
        String url = deviceServiceBaseUrl + "/api/v1/internal/devices/commands/" + commandId + "/dispatched";

        Result<Boolean> result = crossServiceHttpExecutor.execute(
                "aiot-device-service.commandDispatched",
                () -> Mono.fromCallable(() -> {
                    ResponseEntity<Result<Boolean>> response = restTemplate.exchange(
                            url,
                            HttpMethod.POST,
                            entity,
                            new ParameterizedTypeReference<Result<Boolean>>() {
                            }
                    );
                    return response.getBody();
                })
        );
        if (result == null || result.getCode() == null || result.getCode() != 200) {
            throw new BusinessException(ResultCode.FAILED, "回填 messageId 失败");
        }
        log.info("Command messageId backfilled, commandId={}, messageId={}", commandId, messageId);
    }
}
