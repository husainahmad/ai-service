package com.harmoni.pos.ai.adapter.in.web;

import com.harmoni.pos.ai.application.port.in.AskBusinessQuestionCommand;
import com.harmoni.pos.ai.application.port.in.AskBusinessQuestionUseCase;
import com.harmoni.pos.ai.application.service.ConversationStore;
import com.harmoni.pos.ai.config.AiProperties;
import com.harmoni.pos.ai.domain.AiAnswer;
import com.harmoni.pos.ai.domain.Conversation;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AiChatController.class)
class AiChatControllerTest {

    private static final String CONTEXT = """
            {
              "page": "dashboard",
              "title": "Dashboard",
              "period": {"from": "2026-12-01", "to": "2026-12-01"},
              "filters": {"orderType": "ALL"},
              "visibleMetrics": {"sales": 4850000},
              "selectedEntity": null,
              "suggestedQuestions": []
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AskBusinessQuestionUseCase useCase;

    @MockitoBean
    private AiProperties properties;

    @MockitoBean
    private ConversationStore conversationStore;

    @Test
    void chat_passesCallerAndBearerToken() throws Exception {
        when(properties.isRequireCaller()).thenReturn(true);
        when(useCase.ask(any())).thenReturn(new AiAnswer(
                "conv-1", "Sales are down.", List.of(), List.of(), List.of(), List.of(), List.of()));

        mockMvc.perform(post("/api/v1/ai/chat")
                        .header("Authorization", "Bearer jwt-token")
                        .header("X-Username", "Kasir1")
                        .header("X-Permissions", "report:view")
                        .header("X-Scopes", "STORE:1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Why are sales down?")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("conv-1"))
                .andExpect(jsonPath("$.answer").value("Sales are down."));

        ArgumentCaptor<AskBusinessQuestionCommand> command =
                ArgumentCaptor.forClass(AskBusinessQuestionCommand.class);
        verify(useCase).ask(command.capture());
        assertThat(command.getValue().caller().username()).isEqualTo("Kasir1");
        assertThat(command.getValue().caller().hasPermission("report:view")).isTrue();
        assertThat(command.getValue().bearerToken()).isEqualTo("jwt-token");
        assertThat(command.getValue().context().page()).isEqualTo("dashboard");
    }

    @Test
    void chat_rejectsMissingCallerIdentity() throws Exception {
        when(properties.isRequireCaller()).thenReturn(true);

        mockMvc.perform(post("/api/v1/ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Why are sales down?")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void history_returnsOwnedConversation() throws Exception {
        when(properties.isRequireCaller()).thenReturn(true);
        Conversation conversation = new Conversation("conv-1", "Kasir1", "STORE:1", "dashboard");
        conversation.append(Conversation.Role.USER, "Why are sales down?", List.of(), 20);
        conversation.append(Conversation.Role.ASSISTANT, "Sales are down.", List.of(), 20);
        when(conversationStore.require(eq("conv-1"), any())).thenReturn(conversation);

        mockMvc.perform(get("/api/v1/ai/conversations/conv-1")
                        .header("X-Username", "Kasir1")
                        .header("X-Scopes", "STORE:1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("conv-1"))
                .andExpect(jsonPath("$.messages[0].role").value("USER"))
                .andExpect(jsonPath("$.messages[1].role").value("ASSISTANT"));
    }

    @Test
    void updateContext_returnsNoContent() throws Exception {
        when(properties.isRequireCaller()).thenReturn(true);

        mockMvc.perform(post("/api/v1/ai/conversations/conv-1/context")
                        .header("X-Username", "Kasir1")
                        .header("X-Scopes", "STORE:1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CONTEXT))
                .andExpect(status().isNoContent());

        verify(conversationStore).updateContext(eq("conv-1"), any(), any());
    }

    private static String body(String message) {
        return """
                {"message": "%s", "context": %s}
                """.formatted(message, CONTEXT);
    }
}
