package com.event_pass.ordenes.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;

@Configuration
public class SqsConfig {

    @Bean
    @ConditionalOnProperty(name = "app.sqs.enabled", havingValue = "true")
    public SqsClient sqsClient() {
        return SqsClient.builder().region(Region.US_EAST_1).build();
    }
}
