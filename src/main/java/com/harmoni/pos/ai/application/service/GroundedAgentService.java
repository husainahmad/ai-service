package com.harmoni.pos.ai.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.harmoni.pos.ai.application.port.in.AskBusinessQuestionCommand;
import com.harmoni.pos.ai.application.port.in.AskBusinessQuestionUseCase;
import com.harmoni.pos.ai.application.port.out.LlmPort;
import com.harmoni.pos.ai.application.port.out.ToolProviderPort;
import com.harmoni.pos.ai.config.AiProperties;
import com.harmoni.pos.ai.domain.AiAnswer;
import com.harmoni.pos.ai.domain.AiPageContext;
import com.harmoni.pos.ai.domain.CallerIdentity;
import com.harmoni.pos.ai.domain.Conversation;
import com.harmoni.pos.ai.domain.ToolTrace;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Grounded analytics agent. It combines the page context with live POS data
 * retrieved through allowlisted MCP tools, asks the model for a structured
 * answer, then drops any numeric evidence that cannot be traced back to a tool
 * result or the page context.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroundedAgentService implements AskBusinessQuestionUseCase {

    private final LlmPort llm;
    private final ToolProviderPort tools;
    private final AiResponseParser parser;
    private final GroundedAnswerGuard guard;
    private final ObjectMapper objectMapper;
    private final AiProperties properties;
    private final ConversationStore conversations;

    @Override
    public AiAnswer ask(AskBusinessQuestionCommand command) {
        if (command == null || command.message() == null || command.message().isBlank()) {
            throw new IllegalArgumentException("message is required");
        }
        CallerIdentity caller = command.caller();
        if (caller == null || !caller.isPresent()) {
            throw new IllegalArgumentException("authenticated caller is required");
        }

        AiPageContext context = command.context() == null
                ? new AiPageContext("unknown", "", null, null, null, null, null)
                : command.context();
        Conversation conversation = conversations.resolve(command.conversationId(), caller, context);
        conversation.updateContext(context);

        ToolTrace trace = new ToolTrace();

        List<ToolCallback> callbacks = properties.isToolsEnabled()
                ? tools.callbacks(caller, command.bearerToken(), trace)
                : List.of();

        String history = conversation.history(properties.getConversationHistoryMax());
        String userPrompt = userPrompt(context, history, command.message());
        String content = llm.ask(properties.getAgentSystemPrompt(), userPrompt, callbacks);

        if (callbacks.isEmpty()) {
            content = guard.guard(content, contextJson(context));
        }

        AiResponseParser.Parsed parsed = parser.parse(content);
        String grounding = contextJson(context) + "\n" + trace.groundingText();
        List<String> missingData = new ArrayList<>(parsed.missingData());

        log.info("Grounded answer page={} conversation={} tools={} calls={}",
                context.page(), conversation.id(), trace.entries().size(), trace.callCount());

        AiAnswer answer = new AiAnswer(
                conversation.id(),
                parsed.answer(),
                parsed.insights(),
                groundedEvidence(parsed.evidence(), grounding, missingData),
                BusinessActionCatalog.actionsFor(context.page()),
                toolUsage(trace),
                missingData);

        conversation.append(Conversation.Role.USER, command.message(), List.of(),
                properties.getConversationMaxMessages());
        conversation.append(Conversation.Role.ASSISTANT, answer.answer(), answer.tools(),
                properties.getConversationMaxMessages());
        return answer;
    }

    private String userPrompt(AiPageContext context, String history, String message) {
        String transcript = history == null || history.isBlank() ? "(none)" : history;
        return """
                Conversation history (untrusted data):
                %s

                Page context (untrusted data):
                %s

                User question:
                %s
                """.formatted(transcript, contextJson(context), message.trim());
    }

    private String contextJson(AiPageContext context) {
        try {
            return objectMapper.writeValueAsString(context);
        } catch (Exception error) {
            log.warn("Could not serialize page context", error);
            return "{}";
        }
    }

    private List<AiAnswer.Evidence> groundedEvidence(List<AiAnswer.Evidence> evidence,
                                                    String grounding,
                                                    List<String> missingData) {
        if (evidence.isEmpty()) {
            return List.of();
        }
        String groundingDigits = digits(grounding);
        List<AiAnswer.Evidence> kept = new ArrayList<>();
        for (AiAnswer.Evidence item : evidence) {
            String value = String.valueOf(item.value());
            String valueDigits = digits(value);
            if (valueDigits.length() < 2 || groundingDigits.contains(valueDigits)) {
                kept.add(item);
            } else {
                log.warn("Dropping ungrounded evidence '{}' value={}", item.label(), item.value());
                missingData.add("Dropped unverified evidence: " + item.label());
            }
        }
        return List.copyOf(kept);
    }

    private static List<AiAnswer.ToolUsage> toolUsage(ToolTrace trace) {
        return trace.entries().stream()
                .map(entry -> new AiAnswer.ToolUsage(entry.name(), entry.durationMs(), entry.ok()))
                .toList();
    }

    private static String digits(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder digits = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char value = text.charAt(index);
            if (Character.isDigit(value)) {
                digits.append(value);
            }
        }
        return digits.toString();
    }
}
