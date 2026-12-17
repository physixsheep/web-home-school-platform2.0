package com.homeschool.platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class HomeSchoolApplication {

    public static void main(String[] args) {
        SpringApplication.run(HomeSchoolApplication.class, args);
    }
}

