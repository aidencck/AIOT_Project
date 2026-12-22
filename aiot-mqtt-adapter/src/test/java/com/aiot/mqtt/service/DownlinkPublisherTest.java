package com.aiot.mqtt.service;

import com.aiot.common.exception.BusinessException;
import com.aiot.mqtt.dto.CommandDispatchMessage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class DownlinkPublisherTest {

    private MqttClient mqttClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private DownlinkPublisher publisher;

    @BeforeEach
    void setUp() {
        mqttClient = mock(MqttClient.class);
        publisher = new DownlinkPublisher(mqttClient, objectMapper, 1);
    }

    @Test
    void publishCommand_shouldPublishToSysTopicWithQos1AndReturnMessageId() throws Exception {
        String messageId = publisher.publishCommand(sample());

        assertThat(messageId).isNotBlank();

        ArgumentCaptor<MqttMessage> captor = ArgumentCaptor.forClass(MqttMessage.class);
        verify(mqttClient).publish(eq("/sys/pk-1/dn-1/command"), captor.capture());
        assertThat(captor.getValue().getQos()).isEqualTo(1);

        JsonNode payload = objectMapper.readTree(captor.getValue().getPayload());
        assertThat(payload.get("commandId").asText()).isEqualTo("cid-1");
        assertThat(payload.get("deviceId").asText()).isEqualTo("gdev-1");
        assertThat(payload.get("productKey").asText()).isEqualTo("pk-1");
        assertThat(payload.get("deviceName").asText()).isEqualTo("dn-1");
        assertThat(payload.get("commandName").asText()).isEqualTo("property.set");
        assertThat(payload.get("status").asText()).isEqualTo("SENT");
        assertThat(payload.get("messageId").asText()).isEqualTo(messageId);
        assertThat(payload.get("traceId").asText()).isEqualTo("trace-1");
    }

    @Test
    void publishCommand_shouldSatisfyDeviceCommandContract() throws Exception {
        publisher.publishCommand(sample());

        ArgumentCaptor<MqttMessage> captor = ArgumentCaptor.forClass(MqttMessage.class);
        verify(mqttClient).publish(anyString(), captor.capture());
        JsonNode payload = objectMapper.readTree(captor.getValue().getPayload());

        JsonNode schema = loadSchema();
        for (JsonNode required : schema.get("required")) {
            String field = required.asText();
            assertThat(payload.has(field)).as("契约 required 字段缺失: " + field).isTrue();
            assertThat(payload.get(field).isNull()).as("契约 required 字段为空: " + field).isFalse();
        }
        JsonNode statusEnum = schema.get("properties").get("status").get("enum");
        assertThat(toStringSet(statusEnum)).contains(payload.get("status").asText());
    }

    @Test
    void publishCommand_shouldReuseProvidedMessageId() throws Exception {
        CommandDispatchMessage message = sample();
        message.setMessageId("fixed-mid");

        String messageId = publisher.publishCommand(message);

        assertThat(messageId).isEqualTo("fixed-mid");
    }

    @Test
    void publishCommand_shouldRejectWhenProductKeyMissing() {
        CommandDispatchMessage message = sample();
        message.setProductKey(null);

        assertThatThrownBy(() -> publisher.publishCommand(message)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(mqttClient);
    }

    @Test
    void publishCommand_shouldRejectWhenDeviceNameMissing() {
        CommandDispatchMessage message = sample();
        message.setDeviceName(" ");

        assertThatThrownBy(() -> publisher.publishCommand(message)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(mqttClient);
    }

    private CommandDispatchMessage sample() {
        return CommandDispatchMessage.builder()
                .commandId("cid-1")
                .deviceId("gdev-1")
                .productKey("pk-1")
                .deviceName("dn-1")
                .commandName("property.set")
                .params(Map.of("power", 1))
                .status("SENT")
                .traceId("trace-1")
                .createdAt(1700000000000L)
                .build();
    }

    private JsonNode loadSchema() throws Exception {
        Path schemaPath = Paths.get("..", "edge", "contracts", "device_command.schema.json");
        return objectMapper.readTree(Files.readAllBytes(schemaPath));
    }

    private java.util.List<String> toStringSet(JsonNode array) {
        java.util.List<String> values = new java.util.ArrayList<>();
        array.forEach(node -> values.add(node.asText()));
        return values;
    }
}
