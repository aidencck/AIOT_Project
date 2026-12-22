package com.aiot.mqtt.controller;

import com.aiot.mqtt.dto.MqttDispatchResponse;
import com.aiot.mqtt.dto.MqttIngressRequest;
import com.aiot.mqtt.service.MqttIngressService;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * MQTT 入站控制器。
 *
 * <p>{@code /api/v1/mqtt/**} 属内部入站路径，鉴权由统一拦截器
 * {@code com.aiot.mqtt.config.AuthInterceptor}（复用 aiot-common 内部鉴权唯一实现）负责，
 * 控制器内不再做方法级 token 校验。</p>
 */
@Hidden
@RestController
@RequestMapping("/api/v1/mqtt")
public class MqttIngressController {

    private final MqttIngressService mqttIngressService;

    public MqttIngressController(MqttIngressService mqttIngressService) {
        this.mqttIngressService = mqttIngressService;
    }

    @PostMapping("/messages")
    public MqttDispatchResponse ingest(@RequestBody MqttIngressRequest request) {
        return mqttIngressService.dispatchToParser(request);
    }
}
