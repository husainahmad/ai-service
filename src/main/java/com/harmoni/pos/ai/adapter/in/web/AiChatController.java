package com.harmoni.pos.ai.adapter.in.web;

import com.harmoni.pos.ai.adapter.in.web.dto.AiChatRequest;
import com.harmoni.pos.ai.adapter.in.web.dto.ConversationResponse;
import com.harmoni.pos.ai.application.port.in.AskBusinessQuestionCommand;
import com.harmoni.pos.ai.application.port.in.AskBusinessQuestionUseCase;
import com.harmoni.pos.ai.application.service.ConversationStore;
import com.harmoni.pos.ai.config.AiProperties;
import com.harmoni.pos.ai.domain.AiAnswer;
import com.harmoni.pos.ai.domain.AiPageContext;
import com.harmoni.pos.ai.domain.CallerIdentity;
import com.harmoni.pos.ai.domain.exception.MissingCallerException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Grounded business-intelligence chat. The gateway injects the caller identity
 * headers after validating the JWT; the same JWT is forwarded to the MCP session
 * so downstream services enforce the caller's scope.
 */
@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
@Tag(name = "Business AI", description = "Grounded business analysis over live POS data")
public class AiChatController {

    private static final String BEARER = "Bearer ";

    private final AskBusinessQuestionUseCase askBusinessQuestionUseCase;
    private final ConversationStore conversationStore;
    private final AiProperties properties;

    @Operation(summary = "Answer a business question using live POS data")
    @PostMapping("/chat")
    public AiAnswer chat(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Username", required = false) String username,
            @RequestHeader(value = "X-Roles", required = false) String roles,
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-Scopes", required = false) String scopes,
            @Valid @RequestBody AiChatRequest request) {

        CallerIdentity caller = caller(username, roles, permissions, scopes);
        return askBusinessQuestionUseCase.ask(new AskBusinessQuestionCommand(
                request.conversationId(),
                request.message(),
                caller,
                bearerToken(authorization),
                request.context()));
    }

    @Operation(summary = "Get the message history of a conversation")
    @GetMapping("/conversations/{conversationId}")
    public ConversationResponse history(
            @PathVariable String conversationId,
            @RequestHeader(value = "X-Username", required = false) String username,
            @RequestHeader(value = "X-Roles", required = false) String roles,
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-Scopes", required = false) String scopes) {
        CallerIdentity caller = caller(username, roles, permissions, scopes);
        return ConversationResponse.from(conversationStore.require(conversationId, caller));
    }

    @Operation(summary = "Update the page context of a conversation")
    @PostMapping("/conversations/{conversationId}/context")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateContext(
            @PathVariable String conversationId,
            @RequestHeader(value = "X-Username", required = false) String username,
            @RequestHeader(value = "X-Roles", required = false) String roles,
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-Scopes", required = false) String scopes,
            @Valid @RequestBody AiPageContext context) {
        CallerIdentity caller = caller(username, roles, permissions, scopes);
        conversationStore.updateContext(conversationId, caller, context);
    }

    private CallerIdentity caller(String username, String roles, String permissions, String scopes) {
        CallerIdentity caller = new CallerIdentity(username, roles, permissions, scopes);
        if (properties.isRequireCaller() && !caller.isPresent()) {
            throw new MissingCallerException();
        }
        return caller;
    }

    private static String bearerToken(String authorization) {
        if (authorization == null || !authorization.startsWith(BEARER)) {
            return "";
        }
        return authorization.substring(BEARER.length()).trim();
    }
}
