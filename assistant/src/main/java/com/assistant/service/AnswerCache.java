package com.assistant.service;

import com.assistant.common.utils.HashUtils;
import com.assistant.config.QaProperties;
import com.assistant.model.dto.question.AnswerResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Answers cached in Redis, keyed by workspace + normalised question. Each workspace has a version
 * number in its keys: bumping it when documents change makes every old answer unreachable at once
 * (they then expire). If Redis is down the cache is skipped, never failing the question.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnswerCache {

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;
    private final QaProperties properties;

    /**
     * The key to read and later write this question's answer under. Taken once, before answering, so an
     * answer built from old documents is never stored under the key for the new ones. Null if Redis is down.
     */
    public String keyFor(UUID workspaceId, String question) {
        try {
            String version = Optional.ofNullable(redis.opsForValue().get(versionKey(workspaceId))).orElse("0");
            return "qa:answer:" + workspaceId + ":" + version + ":" + HashUtils.sha256Hex(normalize(question));
        } catch (RuntimeException ex) {
            log.warn("Answer cache unavailable, answering without it: {}", ex.getMessage());
            return null;
        }
    }

    public Optional<AnswerResponse> get(String key) {
        if (key == null) {
            return Optional.empty();
        }
        try {
            String json = redis.opsForValue().get(key);
            return json == null ? Optional.empty() : Optional.of(jsonMapper.readValue(json, AnswerResponse.class));
        } catch (RuntimeException ex) {
            log.warn("Could not read cached answer: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public void put(String key, AnswerResponse answer) {
        if (key == null) {
            return;
        }
        try {
            redis.opsForValue().set(key, jsonMapper.writeValueAsString(answer), properties.getCacheTtl());
        } catch (RuntimeException ex) {
            log.warn("Could not cache answer: {}", ex.getMessage());
        }
    }

    /** Call whenever a workspace's documents change. */
    public void evictWorkspace(UUID workspaceId) {
        try {
            redis.opsForValue().increment(versionKey(workspaceId));
        } catch (RuntimeException ex) {
            log.warn("Could not clear cached answers for workspace {}: {}", workspaceId, ex.getMessage());
        }
    }

    /** "  What is the  Leave Policy?? " and "what is the leave policy" share a cache entry. */
    static String normalize(String question) {
        return question.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replaceAll("[\\s?.!]+$", "");
    }

    private static String versionKey(UUID workspaceId) {
        return "qa:version:" + workspaceId;
    }
}
