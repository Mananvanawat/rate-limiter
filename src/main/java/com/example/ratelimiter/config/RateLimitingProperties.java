package com.example.ratelimiter.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@Data
@ConfigurationProperties(prefix = "rate-limiter")
public class RateLimitingProperties {
    private long capacity = 10;
    private int refillRate = 5;
    private int timeout = 5000;
    private String apiServerUrl = "http://localost:8080";

}