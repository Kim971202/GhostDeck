package com.ghostdeck;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class GhostDeckApplication {

    public static void main(String[] args) {
        SpringApplication.run(GhostDeckApplication.class, args);
    }
}
