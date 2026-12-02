package com.harmoni.pos.ai.adapter.out.ai;

import com.harmoni.pos.ai.application.port.out.LlmPort;
import com.harmoni.pos.ai.config.AiProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class LlmAdapter implements LlmPort {

    private static final String DISABLED = "AI assistant is currently disabled.";
    private static final String FALLBACK = "I could not generate a reply. Please try again.";

    @Qualifier("dashboardChatClient")
    private final ChatClient dashboardChatClient;
    private final AiProperties properties;

    @Override
    public String ask(String systemPrompt, String userPrompt, List<ToolCallback> tools) {
        if (!properties.isEnabled()) {
            return DISABLED;
        }
        OpenAiChatOptions.Builder options = OpenAiChatOptions.builder();
        if (tools != null && !tools.isEmpty()) {
            options.toolCallbacks(tools);
        }
        String reply = dashboardChatClient.prompt()
                .options(options.build())
                .system(systemPrompt)
                .user(userPrompt)
                .call()
                .content();
        return reply == null || reply.isBlank() ? FALLBACK : reply;
    }
}
