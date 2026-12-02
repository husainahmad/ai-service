package com.harmoni.pos.ai.domain;

import java.util.List;

/**
 * Structured assistant answer. Numeric evidence is expected to be traceable to
 * tool results; the agent service drops ungrounded evidence before returning.
 */
public record AiAnswer(
        String conversationId,
        String answer,
        List<Insight> insights,
        List<Evidence> evidence,
        List<Action> actions,
        List<ToolUsage> tools,
        List<String> missingData) {

    public AiAnswer {
        insights = insights == null ? List.of() : List.copyOf(insights);
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
        actions = actions == null ? List.of() : List.copyOf(actions);
        tools = tools == null ? List.of() : List.copyOf(tools);
        missingData = missingData == null ? List.of() : List.copyOf(missingData);
    }

    public record Insight(String title, String description, String severity) {
    }

    public record Evidence(String label, Object value, String unit, String tool) {
    }

    public record Action(String label, String type, String route) {
    }

    public record ToolUsage(String name, long durationMs, boolean ok) {
    }
}
