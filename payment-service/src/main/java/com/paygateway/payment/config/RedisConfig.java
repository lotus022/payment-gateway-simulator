package com.paygateway.payment.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@EnableCaching
public class RedisConfig {
    public static final Duration TTL_IDEMPOTENCY = Duration.ofHours(24);
}
