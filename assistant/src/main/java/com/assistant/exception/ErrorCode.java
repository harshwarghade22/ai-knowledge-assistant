package com.assistant.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Every error the API can return, with its HTTP status and default message. */
@Getter
public enum ErrorCode {

    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "The request is invalid"),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "The request body could not be read"),
    EMPTY_FILE(HttpStatus.BAD_REQUEST, "The file is empty"),
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "The file is too large"),
    UNSUPPORTED_FILE_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only PDF and Markdown (.md) files are supported"),

    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Authentication is required"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Email or password is incorrect"),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "The refresh token is invalid or expired"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "You do not have permission to do this"),
    REGISTRATION_CLOSED(HttpStatus.FORBIDDEN, "Sign-up is closed on this site; use the demo account"),

    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "No user is registered with that email"),
    WORKSPACE_NOT_FOUND(HttpStatus.NOT_FOUND, "Workspace not found"),
    DOCUMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Document not found"),

    EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT, "An account with this email already exists"),
    ALREADY_A_MEMBER(HttpStatus.CONFLICT, "This user is already a member of the workspace"),

    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Too many questions in this workspace; try again in a minute"),
    ANSWER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "The answer could not be generated; try again shortly"),

    STORAGE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "File storage is unavailable; try again shortly"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }
}
