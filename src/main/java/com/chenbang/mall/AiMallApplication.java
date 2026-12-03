package com.chenbang.mall;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@MapperScan("com.chenbang.mall.mapper")
public class AiMallApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiMallApplication.class, args);
    }
}
