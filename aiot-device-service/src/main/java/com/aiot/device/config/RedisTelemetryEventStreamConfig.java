package com.aiot.device.config;

import com.aiot.common.config.RedisStreamListenerContainerFactory;
import com.aiot.device.listener.TelemetryStreamSubscriber;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;

@Configuration
public class RedisTelemetryEventStreamConfig {

    @Bean(initMethod = "start", destroyMethod = "stop")
    public StreamMessageListenerContainer<String, MapRecord<String, String, String>> telemetryEventStreamContainer(
            RedisConnectionFactory connectionFactory,
            StringRedisTemplate stringRedisTemplate,
            TelemetryStreamSubscriber subscriber,
            @Value("${aiot.events.telemetry-stream:aiot:stream:telemetry}") String telemetryStream,
            @Value("${aiot.events.telemetry-stream-group:aiot-device-service-telemetry-group}") String group,
            @Value("${aiot.events.telemetry-stream-consumer:aiot-device-service-telemetry}") String consumer) {
        return RedisStreamListenerContainerFactory.create(
                connectionFactory,
                stringRedisTemplate,
                subscriber,
                telemetryStream,
                group,
                consumer,
                2000L,
                64,
                "DeviceServiceTelemetry");
    }
}
