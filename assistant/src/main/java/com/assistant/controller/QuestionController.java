package com.assistant.controller;

import com.assistant.exception.ApiException;
import com.assistant.exception.ErrorCode;
import com.assistant.exception.ExceptionResponse;
import com.assistant.model.dto.PageResponse;
import com.assistant.model.dto.question.AnswerResponse;
import com.assistant.model.dto.question.AskRequest;
import com.assistant.model.dto.question.QuestionResponse;
import com.assistant.security.CurrentUserId;
import com.assistant.service.QuestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/workspaces/{workspaceId}/questions")
@RequiredArgsConstructor
@Tag(name = "Questions")
public class QuestionController {

    private static final long STREAM_TIMEOUT_MS = 120_000;

    private final QuestionService questionService;

    @PostMapping
    @Operation(summary = "Ask a question; the answer streams back as server-sent events",
            description = "Events: 'token' {\"text\": \"...\"} for each piece of the answer, then 'done' with the full "
                    + "answer and its citations, or 'error' if it could not be generated. Membership and the rate "
                    + "limit are checked first and fail as normal JSON errors (404, 429).")
    public SseEmitter ask(@CurrentUserId UUID userId,
                          @PathVariable UUID workspaceId,
                          @Valid @RequestBody AskRequest request) {
        questionService.checkCanAsk(userId, workspaceId);

        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        // The user ID is passed explicitly, so the answering thread needs no security context
        Thread.startVirtualThread(() -> {
            try {
                AnswerResponse answer = questionService.answer(userId, workspaceId, request.getQuestion(),
                        text -> send(emitter, "token", Map.of("text", text)));
                send(emitter, "done", answer);
            } catch (ApiException ex) {
                trySend(emitter, "error", ExceptionResponse.of(ex.getErrorCode(), ex.getMessage()));
            } catch (RuntimeException ex) {
                log.warn("Answer stream ended early in workspace {}: {}", workspaceId, ex.getMessage());
                trySend(emitter, "error", ExceptionResponse.of(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getDefaultMessage()));
            } finally {
                emitter.complete();
            }
        });
        return emitter;
    }

    @GetMapping
    @Operation(summary = "Question history for the workspace, newest first")
    public PageResponse<QuestionResponse> history(@CurrentUserId UUID userId,
                                                  @PathVariable UUID workspaceId,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return questionService.history(userId, workspaceId, page, size);
    }

    /** Data is sent as JSON, so leading spaces in answer text survive (SSE strips one after "data:"). */
    private static void send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException ex) {
            throw new UncheckedIOException("Client disconnected", ex);
        }
    }

    private static void trySend(SseEmitter emitter, String event, Object data) {
        try {
            send(emitter, event, data);
        } catch (RuntimeException ignored) {
            // the client has gone; nothing left to tell it
        }
    }
}
