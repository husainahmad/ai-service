package com.harmoni.pos.ai.adapter.in.web.dto;

import com.harmoni.pos.ai.domain.AiPageContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Grounded chat request. {@code context} is informational only and is never used
 * to derive authorization scope.
 */
public record AiChatRequest(
        @Size(max = 64) String conversationId,
        @NotBlank @Size(max = 2000) String message,
        @NotNull @Valid AiPageContext context) {
}
