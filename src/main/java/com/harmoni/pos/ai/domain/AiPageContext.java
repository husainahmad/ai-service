package com.harmoni.pos.ai.domain;

import java.util.List;
import java.util.Map;

/**
 * Structured page context sent by the dashboard. It is informational only: it
 * must never be used to derive or widen authorization scope.
 */
public record AiPageContext(
        String page,
        String title,
        Period period,
        Map<String, Object> filters,
        Map<String, Object> visibleMetrics,
        SelectedEntity selectedEntity,
        List<String> suggestedQuestions,
        Map<String, Object> deterministicInsights) {

    /**
     * Keeps callers that do not supply pre-computed insights.
     */
    public AiPageContext(String page, String title, Period period, Map<String, Object> filters,
                         Map<String, Object> visibleMetrics, SelectedEntity selectedEntity,
                         List<String> suggestedQuestions) {
        this(page, title, period, filters, visibleMetrics, selectedEntity, suggestedQuestions, null);
    }

    public AiPageContext {
        page = page == null || page.isBlank() ? "unknown" : page.trim();
        title = title == null ? "" : title.trim();
        filters = filters == null ? Map.of() : Map.copyOf(filters);
        visibleMetrics = visibleMetrics == null ? Map.of() : Map.copyOf(visibleMetrics);
        suggestedQuestions = suggestedQuestions == null ? List.of() : List.copyOf(suggestedQuestions);
        deterministicInsights = deterministicInsights == null ? Map.of() : Map.copyOf(deterministicInsights);
    }

    public record Period(String from, String to) {
    }

    public record SelectedEntity(String type, String id, String label) {
    }
}
