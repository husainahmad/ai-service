package com.harmoni.pos.ai.application.port.out;

import org.springframework.ai.tool.ToolCallback;

import java.util.List;

public interface LlmPort {

    /**
     * Runs a grounded agent turn with the supplied tools.
     *
     * @param systemPrompt the agent policy and output contract
     * @param userPrompt   the page context and user question
     * @param tools        the allowlisted tool callbacks, may be empty
     * @return the model's raw content, expected to follow the output contract
     */
    String ask(String systemPrompt, String userPrompt, List<ToolCallback> tools);
}
