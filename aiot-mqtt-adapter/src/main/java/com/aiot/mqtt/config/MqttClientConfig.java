package com.aiot.mqtt.config;

import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/**
 * Implements [T1] 下行 MQTT 客户端配置。
 *
 * <p>仅在 {@code aiot.mqtt.downlink.enabled=true} 时创建 {@link MqttClient} Bean，
 * 便于测试关闭与替换为 mock。凭据（username/password）只来自环境变量，禁止硬编码。</p>
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "aiot.mqtt.downlink.enabled", havingValue = "true")
public class MqttClientConfig {

    @Bean(destroyMethod = "close")
    public MqttClient mqttClient(
            @Value("${aiot.mqtt.broker-url:tcp://127.0.0.1:1883}") String brokerUrl,
            @Value("${aiot.mqtt.client-id:aiot-mqtt-adapter-downlink}") String clientId,
            @Value("${aiot.mqtt.username:}") String username,
            @Value("${aiot.mqtt.password:}") String password,
            @Value("${aiot.mqtt.keep-alive-seconds:60}") int keepAliveSeconds,
            @Value("${aiot.mqtt.clean-session:true}") boolean cleanSession) throws MqttException {
        MqttClient client = new MqttClient(brokerUrl, clientId, new MemoryPersistence());
        MqttConnectOptions options = new MqttConnectOptions();
        options.setCleanSession(cleanSession);
        options.setKeepAliveInterval(Math.max(keepAliveSeconds, 5));
        options.setAutomaticReconnect(true);
        if (StringUtils.hasText(username)) {
            options.setUserName(username);
        }
        if (StringUtils.hasText(password)) {
            options.setPassword(password.toCharArray());
        }
        client.connect(options);
        log.info("MQTT downlink client connected, brokerUrl={}, clientId={}, cleanSession={}",
                brokerUrl, clientId, cleanSession);
        return client;
    }
}
