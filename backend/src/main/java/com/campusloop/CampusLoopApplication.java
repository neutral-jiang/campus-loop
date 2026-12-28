package com.campusloop;

import com.campusloop.security.JwtProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@MapperScan("com.campusloop.**.mapper")
@EnableConfigurationProperties(JwtProperties.class)
public class CampusLoopApplication {

    public static void main(String[] args) {
        SpringApplication.run(CampusLoopApplication.class, args);
    }
}
