package com.assistant.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.time.Duration;

/** Question answering settings, bound from {@code app.qa.*}. */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.qa")
public class QaProperties {

    /** Chunks each search (vector and keyword) returns before the two lists are merged. */
    private int candidates = 20;

    /** Chunks given to the model after merging. */
    private int topK = 6;

    /**
     * A chunk found only by vector search counts as relevant when its cosine distance to the question
     * is at most this. Measured with nomic-embed-text: matching questions ~0.34-0.37, unrelated ~0.58+.
     */
    private double maxDistance = 0.5;

    /** Questions allowed per workspace per minute. */
    private int rateLimitPerMinute = 30;

    /** How long a cached answer is kept (it is also dropped as soon as the workspace's documents change). */
    private Duration cacheTtl = Duration.ofHours(24);

    /** Model prices in USD per million tokens, for the usage report (gpt-5.4-mini standard rates, Dec 2026). */
    private BigDecimal priceInputPerMillion = new BigDecimal("0.75");
    private BigDecimal priceOutputPerMillion = new BigDecimal("4.50");
}
