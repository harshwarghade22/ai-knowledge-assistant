package com.assistant.service;

import com.assistant.config.QaProperties;
import com.assistant.exception.ApiException;
import com.assistant.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

/** Questions per workspace per minute, counted in Redis. If Redis is down, questions are allowed. */
@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimiter {

    private final StringRedisTemplate redis;
    private final QaProperties properties;

    // shortcut: fixed one-minute windows allow up to 2x the limit across a minute boundary; use a sliding window if that matters
    public void checkQuestion(UUID workspaceId) {
        Long count;
        try {
            String key = "qa:rate:" + workspaceId + ":" + System.currentTimeMillis() / 60_000;
            count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, Duration.ofMinutes(2));
            }
        } catch (RuntimeException ex) {
            log.warn("Rate limiter unavailable, allowing the question: {}", ex.getMessage());
            return;
        }
        if (count != null && count > properties.getRateLimitPerMinute()) {
            throw new ApiException(ErrorCode.RATE_LIMITED);
        }
    }
}
