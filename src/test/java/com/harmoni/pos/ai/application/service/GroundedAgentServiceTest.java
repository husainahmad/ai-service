package com.harmoni.pos.ai.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.harmoni.pos.ai.application.port.in.AskBusinessQuestionCommand;
import com.harmoni.pos.ai.application.port.out.LlmPort;
import com.harmoni.pos.ai.application.port.out.ToolProviderPort;
import com.harmoni.pos.ai.config.AiProperties;
import com.harmoni.pos.ai.domain.AiAnswer;
import com.harmoni.pos.ai.domain.AiPageContext;
import com.harmoni.pos.ai.domain.CallerIdentity;
import com.harmoni.pos.ai.domain.ToolTrace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroundedAgentServiceTest {

    private static final CallerIdentity CALLER =
            new CallerIdentity("Kasir1", "CASHIER", "report:view", "STORE:1");

    @Mock
    private LlmPort llm;

    @Mock
    private ToolProviderPort tools;

    private final AiProperties properties = new AiProperties();

    private GroundedAgentService service() {
        return new GroundedAgentService(llm, tools, new AiResponseParser(new ObjectMapper()),
                new GroundedAnswerGuard(), new ObjectMapper(), properties,
                new ConversationStore(properties));
    }

    @Test
    void keepsEvidenceGroundedInPageContext() {
        when(tools.callbacks(any(), anyString(), any(ToolTrace.class))).thenReturn(List.of());
        when(llm.ask(anyString(), anyString(), anyList())).thenReturn("""
                {"answer":"Sales were 4,850,000.","insights":[],
                 "evidence":[{"label":"Sales","value":4850000,"unit":"CURRENCY"}],
                 "missingData":[]}
                """);

        AiAnswer answer = service().ask(command("Why are sales down?"));

        assertThat(answer.evidence()).hasSize(1);
        assertThat(answer.missingData()).isEmpty();
        assertThat(answer.actions()).extracting(AiAnswer.Action::route).contains("/report");
        assertThat(answer.conversationId()).isNotBlank();
    }

    @Test
    void dropsUngroundedEvidenceWhenToolsAreAvailable() {
        when(tools.callbacks(any(), anyString(), any(ToolTrace.class)))
                .thenReturn(List.of(dummyTool()));
        when(llm.ask(anyString(), anyString(), anyList())).thenReturn("""
                {"answer":"Sales were 9,999,999.","insights":[],
                 "evidence":[{"label":"Sales","value":9999999,"unit":"CURRENCY"}],
                 "missingData":[]}
                """);

        AiAnswer answer = service().ask(command("Why are sales down?"));

        assertThat(answer.evidence()).isEmpty();
        assertThat(answer.missingData()).anySatisfy(value ->
                assertThat(value).contains("Dropped unverified evidence"));
    }

    @Test
    void fallsBackToPlainTextAnswerWhenModelDoesNotReturnJson() {
        when(tools.callbacks(any(), anyString(), any(ToolTrace.class))).thenReturn(List.of());
        when(llm.ask(anyString(), anyString(), anyList()))
                .thenReturn("Sales are lower than yesterday.");

        AiAnswer answer = service().ask(command("Why are sales down?"));

        assertThat(answer.answer()).isEqualTo("Sales are lower than yesterday.");
        assertThat(answer.insights()).isEmpty();
    }

    @Test
    void followUpQuestionIncludesConversationHistory() {
        ConversationStore store = new ConversationStore(properties);
        GroundedAgentService agent = new GroundedAgentService(llm, tools,
                new AiResponseParser(new ObjectMapper()), new GroundedAnswerGuard(),
                new ObjectMapper(), properties, store);
        when(tools.callbacks(any(), anyString(), any(ToolTrace.class))).thenReturn(List.of());
        when(llm.ask(anyString(), anyString(), anyList())).thenReturn("""
                {"answer":"Sales were 4,850,000.","insights":[],
                 "evidence":[{"label":"Sales","value":4850000,"unit":"CURRENCY"}],
                 "missingData":[]}
                """);

        AiAnswer first = agent.ask(command("Why are sales down?"));
        agent.ask(new AskBusinessQuestionCommand(first.conversationId(), "And why is that?",
                CALLER, "jwt-token", context()));

        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        verify(llm, org.mockito.Mockito.times(2)).ask(anyString(), prompts.capture(), anyList());
        assertThat(prompts.getAllValues().get(1))
                .contains("Conversation history")
                .contains("Why are sales down?");
    }

    @Test
    void includesDeterministicInsightsInPromptAndAcceptsThemAsEvidence() {
        when(tools.callbacks(any(), anyString(), any(ToolTrace.class)))
                .thenReturn(List.of(dummyTool()));
        when(llm.ask(anyString(), anyString(), anyList())).thenReturn("""
                {"answer":"Average order value is Rp 26.000.","insights":[],
                 "evidence":[{"label":"Average order value","value":26000,"unit":"CURRENCY"}],
                 "missingData":[]}
                """);
        AiPageContext context = new AiPageContext("dashboard", "Dashboard",
                new AiPageContext.Period("2026-12-01", "2026-12-01"),
                Map.of("orderType", "ALL"),
                Map.of("sales", 4850000, "transactions", 186),
                null, List.of(),
                Map.of("averageOrderValue", "Rp 26.000", "totalSales", "Rp 4.850.000"));

        AiAnswer answer = service().ask(new AskBusinessQuestionCommand(
                null, "What is the average order value?", CALLER, "jwt-token", context));

        assertThat(answer.evidence()).hasSize(1);
        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        verify(llm).ask(anyString(), prompts.capture(), anyList());
        assertThat(prompts.getValue())
                .contains("deterministicInsights")
                .contains("averageOrderValue");
    }

    @Test
    void requiresAuthenticatedCaller() {
        AskBusinessQuestionCommand missingCaller = new AskBusinessQuestionCommand(
                null, "Why are sales down?", new CallerIdentity("", "", "", ""),
                "token", context());

        assertThatThrownBy(() -> service().ask(missingCaller))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("caller");
    }

    private AskBusinessQuestionCommand command(String message) {
        return new AskBusinessQuestionCommand(null, message, CALLER, "jwt-token", context());
    }

    private static AiPageContext context() {
        return new AiPageContext("dashboard", "Dashboard",
                new AiPageContext.Period("2026-12-01", "2026-12-01"),
                Map.of("orderType", "ALL"),
                Map.of("sales", 4850000, "transactions", 186),
                null, List.of());
    }

    private static ToolCallback dummyTool() {
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return ToolDefinition.builder()
                        .name("pos_get_sales_summary")
                        .description("test")
                        .inputSchema("{}")
                        .build();
            }

            @Override
            public String call(String toolInput) {
                return "{}";
            }
        };
    }
}
