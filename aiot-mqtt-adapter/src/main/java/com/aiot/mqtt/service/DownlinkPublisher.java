package com.aiot.mqtt.service;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.mqtt.dto.CommandDispatchMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.UUID;

/**
 * Implements [T1] 指令下行发布器：将云端指令以 JSON 发布到 EMQX 下行 topic。
 *
 * <p>topic 约定：{@code /sys/{productKey}/{deviceName}/command}。
 * 检索 edge/aiot-edge-agent 未发现自定义下行 topic 约定（其仅 HTTP 上报），
 * 故采用平台统一 MQTT 下行约定，QoS=1。</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "aiot.mqtt.downlink.enabled", havingValue = "true")
public class DownlinkPublisher {

    private final MqttClient mqttClient;
    private final ObjectMapper objectMapper;
    private final int qos;

    public DownlinkPublisher(MqttClient mqttClient,
                             ObjectMapper objectMapper,
                             @Value("${aiot.mqtt.qos:1}") int qos) {
        this.mqttClient = mqttClient;
        this.objectMapper = objectMapper;
        this.qos = qos;
    }

    /**
     * 发布下行指令。
     *
     * @param command 下行消息（messageId 为空时自动生成，保证与回填口径一致）
     * @return 下行消息 ID（MQTT/EMQX 侧）
     */
    public String publishCommand(CommandDispatchMessage command) throws MqttException {
        if (command == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "下行指令不能为空");
        }
        if (!StringUtils.hasText(command.getCommandId())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "commandId 不能为空");
        }
        if (!StringUtils.hasText(command.getProductKey()) || !StringUtils.hasText(command.getDeviceName())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "productKey/deviceName 缺失，无法拼接下行 topic");
        }
        if (!StringUtils.hasText(command.getMessageId())) {
            command.setMessageId(UUID.randomUUID().toString().replace("-", ""));
        }
        String topic = buildTopic(command.getProductKey(), command.getDeviceName());
        byte[] payload = serialize(command);
        MqttMessage mqttMessage = new MqttMessage(payload);
        mqttMessage.setQos(qos);
        mqttClient.publish(topic, mqttMessage);
        log.info("Downlink command published, topic={}, commandId={}, messageId={}, qos={}",
                topic, command.getCommandId(), command.getMessageId(), qos);
        return command.getMessageId();
    }

    /** 下行 topic：{@code /sys/{productKey}/{deviceName}/command}。 */
    public static String buildTopic(String productKey, String deviceName) {
        return "/sys/" + productKey + "/" + deviceName + "/command";
    }

    private byte[] serialize(CommandDispatchMessage command) {
        try {
            return objectMapper.writeValueAsBytes(command);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ResultCode.FAILED, "下行 payload 序列化失败");
        }
    }
}
