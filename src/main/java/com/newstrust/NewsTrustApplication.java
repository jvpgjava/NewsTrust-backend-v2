package com.newstrust;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class NewsTrustApplication {

    public static void main(String[] args) {
        SpringApplication.run(NewsTrustApplication.class, args);
    }
}
