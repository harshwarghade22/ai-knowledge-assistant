package com.assistant.controller;

import com.assistant.model.dto.usage.UsageResponse;
import com.assistant.security.CurrentUserId;
import com.assistant.service.QuestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

@RestController
@RequestMapping("/api/workspaces/{workspaceId}/usage")
@RequiredArgsConstructor
@Tag(name = "Usage")
public class UsageController {

    private final QuestionService questionService;

    @GetMapping
    @Operation(summary = "Questions, tokens and estimated cost for a date range (UTC, inclusive; default: this month)")
    public UsageResponse usage(@CurrentUserId UUID userId,
                               @PathVariable UUID workspaceId,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        return questionService.usage(userId, workspaceId,
                from != null ? from : today.withDayOfMonth(1),
                to != null ? to : today);
    }
}
