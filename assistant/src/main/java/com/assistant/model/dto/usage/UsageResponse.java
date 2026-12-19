package com.assistant.model.dto.usage;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@AllArgsConstructor
public class UsageResponse {

    private LocalDate from;
    private LocalDate to;
    private long questions;
    private long cachedQuestions;
    private long promptTokens;
    private long completionTokens;
    /** Estimated from the configured per-token prices (app.qa.price-*). */
    private BigDecimal estimatedCostUsd;
}
