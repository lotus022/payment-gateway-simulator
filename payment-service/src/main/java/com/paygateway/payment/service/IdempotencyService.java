package com.paygateway.payment.service;


import com.paygateway.common.dto.PaymentResponse;
import com.paygateway.payment.config.RedisConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class IdempotencyService {

    private static final String PREFIX = "idem:";
    private final StringRedisTemplate redis;
    //@Autowired
    private final JsonMapper mapper = JsonMapper.builder().build();
    public Optional<PaymentResponse> check(String key) {
        try {
            String json = redis.opsForValue().get(PREFIX + key);
            if (json == null) {
                log.debug("Idempotency MISS key={}", key);
                return Optional.empty();
            }
            log.info("Idempotency HIT key={}", key);
            return Optional.of(mapper.readValue(json, PaymentResponse.class));
        } catch (Exception e) {
            log.error("Redis check failed, failing open: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public void store(String key, PaymentResponse response) {
        try {
            redis.opsForValue().set(PREFIX + key,
                    mapper.writeValueAsString(response), RedisConfig.TTL_IDEMPOTENCY);
        } catch (Exception e) {
            log.error("Redis store failed, payment is safe in MySQL: {}", e.getMessage());
        }
    }

    public boolean exists(String key) {
        try { return Boolean.TRUE.equals(redis.hasKey(PREFIX + key)); }
        catch (Exception e) { return false; }
    }

    public void invalidate(String key) {
        try { redis.delete(PREFIX + key); } catch (Exception ignored) {}
    }

    public long getRemainingTtlSeconds(String key) {
        try {
            Long ttl = redis.getExpire(PREFIX + key);
            return ttl != null ? ttl : -2L;
        } catch (Exception e) { return -2L; }
    }
}