package com.github.n_ry.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class MysticaHubAPI {
    static void main(String[] args) {
        SpringApplication.run(MysticaHubAPI.class, args);
    }

}
