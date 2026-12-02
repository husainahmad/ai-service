package com.harmoni.pos.ai.adapter.in.web.handler;

import com.harmoni.pos.ai.domain.exception.ConversationAccessException;
import com.harmoni.pos.ai.domain.exception.ConversationNotFoundException;
import com.harmoni.pos.ai.domain.exception.MissingCallerException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException e) {
        return ResponseEntity.badRequest().body(error(400, "VALIDATION_ERROR", "Request validation failed"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(error(400, "INVALID_REQUEST",
                e.getMessage() == null ? "Invalid request" : e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalState(IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error(500, "INTERNAL_ERROR",
                e.getMessage() == null ? "Internal error" : e.getMessage()));
    }

    @ExceptionHandler(MissingCallerException.class)
    public ResponseEntity<Map<String, Object>> handleMissingCaller(MissingCallerException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(error(401, "UNAUTHORIZED", e.getMessage()));
    }

    @ExceptionHandler(ConversationNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleConversationNotFound(ConversationNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(error(404, "CONVERSATION_NOT_FOUND", e.getMessage()));
    }

    @ExceptionHandler(ConversationAccessException.class)
    public ResponseEntity<Map<String, Object>> handleConversationAccess(ConversationAccessException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(error(403, "CONVERSATION_FORBIDDEN", e.getMessage()));
    }

    private static Map<String, Object> error(int status, String code, String message) {
        return Map.of("timestamp", Instant.now().toString(), "status", status,
                "code", code, "message", message);
    }
}
