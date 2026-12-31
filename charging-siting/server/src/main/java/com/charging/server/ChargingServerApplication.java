package com.charging.server;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.charging.server.mapper")
public class ChargingServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChargingServerApplication.class, args);
    }
}
