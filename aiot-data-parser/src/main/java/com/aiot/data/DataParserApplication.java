package com.aiot.data;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.ComponentScan;

@OpenAPIDefinition(
        info = @Info(
                title = "AIoT Data Parser API",
                version = "v1",
                description = "数据解析服务相关接口文档：设备数据解析与 AI 知识库内部接口"
        )
)
@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
@ComponentScan(basePackages = {"com.aiot"})
@EnableDiscoveryClient
public class DataParserApplication {
    public static void main(String[] args) {
        SpringApplication.run(DataParserApplication.class, args);
    }
}
