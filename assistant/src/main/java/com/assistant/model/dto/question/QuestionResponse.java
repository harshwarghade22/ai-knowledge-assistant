package com.assistant.model.dto.question;

import com.assistant.model.Question;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One entry in a workspace's question history. */
@Getter
@AllArgsConstructor
public class QuestionResponse {

    private UUID id;
    private UUID userId;
    private String question;
    private String answer;
    private List<CitationResponse> citations;
    private boolean cached;
    private long latencyMs;
    private int promptTokens;
    private int completionTokens;
    private Instant createdAt;

    public static QuestionResponse from(Question q) {
        List<CitationResponse> citations = q.getCitations().stream().map(CitationResponse::from).toList();
        return new QuestionResponse(q.getId(), q.getUserId(), q.getQuestion(), q.getAnswer(), citations,
                q.isCached(), q.getLatencyMs(), q.getPromptTokens(), q.getCompletionTokens(), q.getCreatedAt());
    }
}
