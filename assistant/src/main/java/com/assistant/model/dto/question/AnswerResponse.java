package com.assistant.model.dto.question;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

/** The final "done" event of an answer stream; also what the answer cache stores. */
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class AnswerResponse {

    private UUID questionId;
    private String answer;
    private List<CitationResponse> citations;
    private boolean cached;
    private long latencyMs;
}
