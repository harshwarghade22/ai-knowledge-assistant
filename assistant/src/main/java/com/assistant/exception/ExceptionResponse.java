package com.assistant.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * The single error shape returned by every endpoint:
 * {@code {"code": "...", "message": "...", "details": {...}}}.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class ExceptionResponse {

    private String code;
    private String message;
    /** Field-level problems, e.g. {"email": "must be a well-formed email address"}. */
    private Map<String, String> details;

    public static ExceptionResponse of(ErrorCode errorCode, String message) {
        return new ExceptionResponse(errorCode.name(), message, null);
    }
}
