package com.kakum.lodge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LodgeApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(LodgeApiApplication.class, args);
    }
}
