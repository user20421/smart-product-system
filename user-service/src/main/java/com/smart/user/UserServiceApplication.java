package com.smart.user;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@MapperScan({"com.smart.system.infrastructure.mapper", "com.smart.member.infrastructure.mapper"})
@SpringBootApplication(scanBasePackages = {"com.smart.system", "com.smart.member"})
public class UserServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(UserServiceApplication.class, args);
    }
}
