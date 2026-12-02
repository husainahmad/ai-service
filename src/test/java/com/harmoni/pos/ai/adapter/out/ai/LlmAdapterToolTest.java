package com.harmoni.pos.ai.adapter.out.ai;

import com.harmoni.pos.ai.config.AiProperties;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LlmAdapterToolTest {

    private static final ToolCallback ORDER_TOOL = new ToolCallback() {
        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                    .name("pos_list_orders")
                    .description("list orders")
                    .inputSchema("{}")
                    .build();
        }

        @Override
        public String call(String toolInput) {
            return "{}";
        }
    };

    private static final class CapturingChatModel implements ChatModel {

        private Prompt prompt;

        @Override
        public ChatResponse call(Prompt prompt) {
            this.prompt = prompt;
            return new ChatResponse(List.of(new Generation(new AssistantMessage("ok"))));
        }

        @Override
        public ChatOptions getDefaultOptions() {
            return OpenAiChatOptions.builder().build();
        }
    }

    @Test
    void passesToolCallbacksToTheModel() {
        CapturingChatModel model = new CapturingChatModel();
        LlmAdapter adapter = new LlmAdapter(ChatClient.builder(model).build(), new AiProperties());

        adapter.ask("system", "user", List.of(ORDER_TOOL));

        assertThat(model.prompt).isNotNull();
        assertThat(model.prompt.getOptions()).isInstanceOf(ToolCallingChatOptions.class);
        ToolCallingChatOptions options = (ToolCallingChatOptions) model.prompt.getOptions();
        assertThat(options.getToolCallbacks())
                .extracting(callback -> callback.getToolDefinition().name())
                .containsExactly("pos_list_orders");
    }
}
