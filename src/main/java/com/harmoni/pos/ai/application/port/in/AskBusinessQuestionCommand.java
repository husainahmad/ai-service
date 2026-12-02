package com.harmoni.pos.ai.application.port.in;

import com.harmoni.pos.ai.domain.AiPageContext;
import com.harmoni.pos.ai.domain.CallerIdentity;

/**
 * A grounded business question with the authenticated caller, page context and
 * bearer token used to open the per-user MCP session.
 */
public record AskBusinessQuestionCommand(
        String conversationId,
        String message,
        CallerIdentity caller,
        String bearerToken,
        AiPageContext context) {
}
