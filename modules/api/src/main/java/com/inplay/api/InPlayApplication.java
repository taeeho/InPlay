package com.inplay.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.inplay")
public class InPlayApplication {

    public static void main(String[] args) {
        SpringApplication.run(InPlayApplication.class, args);
    }
}
