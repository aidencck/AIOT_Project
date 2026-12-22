package com.aiot.mqtt;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@OpenAPIDefinition(
        info = @Info(
                title = "AIoT MQTT Adapter API",
                version = "v1",
                description = "MQTT 适配器相关接口文档：MQTT 设备入站与内部通道接口"
        )
)
@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
@EnableScheduling
@ComponentScan(basePackages = {"com.aiot"})
public class MqttAdapterApplication {
    public static void main(String[] args) {
        SpringApplication.run(MqttAdapterApplication.class, args);
    }
}
