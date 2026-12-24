package com.aiot.shadow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

// shadow-service 无任何 JDBC/DB 依赖（仅 Redis Streams），但 aiot-common 传递引入 mybatis-plus-spring-boot3-starter
// 会触发 DataSourceAutoConfiguration，缺 spring.datasource.url 时 Hikari 报 "Failed to determine a suitable driver class"。
// 显式排除，与 mqtt-adapter/data-parser 同口径。
@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
@ComponentScan(basePackages = {"com.aiot"})
@EnableScheduling
public class ShadowApplication {
    public static void main(String[] args) {
        SpringApplication.run(ShadowApplication.class, args);
    }
}
