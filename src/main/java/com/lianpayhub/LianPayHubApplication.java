package com.lianpayhub;

import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LianPayHubApplication {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(LianPayHubApplication.class);
        // Load server settings after packaged profile defaults, including application-prod.yml.
        app.setDefaultProperties(Map.of("spring.config.additional-location", "optional:file:./config.yml"));
        app.run(args);
    }
}
