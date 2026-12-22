package com.aiot.mqtt.config;

import com.aiot.common.config.RedisStreamListenerContainerFactory;
import com.aiot.mqtt.listener.CommandDispatchSubscriber;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;

/**
 * Implements [T1] 指令下行 Redis Stream 消费容器：consumer group + 多消费者 + ACK。
 */
@Configuration
@ConditionalOnProperty(name = "aiot.mqtt.downlink.enabled", havingValue = "true")
public class CommandDispatchStreamConfig {

    @Bean(initMethod = "start", destroyMethod = "stop")
    public StreamMessageListenerContainer<String, MapRecord<String, String, String>> commandDispatchStreamContainer(
            RedisConnectionFactory connectionFactory,
            StringRedisTemplate stringRedisTemplate,
            CommandDispatchSubscriber commandDispatchSubscriber,
            MeterRegistry meterRegistry,
            @Value("${aiot.events.device-status-stream:aiot:stream:device-event}") String stream,
            @Value("${aiot.events.command-dispatch-stream-group:aiot-mqtt-adapter-group}") String group,
            @Value("${aiot.events.command-dispatch-stream-consumer:aiot-mqtt-adapter}") String consumer,
            @Value("${aiot.events.consume.consumer-count:2}") int consumerCount,
            @Value("${aiot.events.consume.poll-timeout-ms:2000}") long pollTimeoutMs,
            @Value("${aiot.events.consume.batch-size:16}") int batchSize) {
        return RedisStreamListenerContainerFactory.create(
                connectionFactory,
                stringRedisTemplate,
                commandDispatchSubscriber,
                stream,
                group,
                consumer,
                consumerCount,
                pollTimeoutMs,
                batchSize,
                meterRegistry,
                "MqttAdapter");
    }
}
