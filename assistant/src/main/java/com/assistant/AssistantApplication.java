package com.assistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point. The same jar runs in two modes:
 * <ul>
 *   <li>API (default profile): REST endpoints for auth, workspaces, documents and questions.</li>
 *   <li>Worker ({@code --spring.profiles.active=worker}): no web server; consumes ingestion jobs from RabbitMQ.</li>
 * </ul>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class AssistantApplication {

    public static void main(String[] args) {
        SpringApplication.run(AssistantApplication.class, args);
    }
}
