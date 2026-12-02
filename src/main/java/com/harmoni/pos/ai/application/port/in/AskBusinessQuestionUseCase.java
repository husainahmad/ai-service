package com.harmoni.pos.ai.application.port.in;

import com.harmoni.pos.ai.domain.AiAnswer;

public interface AskBusinessQuestionUseCase {

    /**
     * Answers a business question using real POS data retrieved through MCP.
     *
     * @param command the question, caller identity and page context
     * @return a grounded, structured answer
     */
    AiAnswer ask(AskBusinessQuestionCommand command);
}
