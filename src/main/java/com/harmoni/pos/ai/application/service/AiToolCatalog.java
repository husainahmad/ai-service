package com.harmoni.pos.ai.application.service;

import java.util.List;
import java.util.Optional;

/**
 * Allowlist of MCP tools exposed to the business agent. Only read tools are
 * exposed in this phase. Names are the real names published by mcp-pos-server;
 * a callback may carry a transport prefix, so matching allows a trailing
 * {@code _name} suffix.
 */
public final class AiToolCatalog {

    /** A tool and the permission the caller needs before it may be invoked. */
    public record ToolPolicy(String name, String permission) {
    }

    private static final List<ToolPolicy> POLICIES = List.of(
            new ToolPolicy("pos_get_sales_summary", "report:view"),
            new ToolPolicy("pos_get_daily_sales", "report:view"),
            new ToolPolicy("pos_get_best_sellers", "report:view"),
            new ToolPolicy("pos_list_orders", "order:view"),
            new ToolPolicy("pos_list_promotions", "menu:view"),
            new ToolPolicy("pos_get_customer_insights", "customer:read"),
            new ToolPolicy("pos_get_retention_overview", "customer:read"));

    private AiToolCatalog() {
    }

    public static List<ToolPolicy> policies() {
        return POLICIES;
    }

    public static List<String> names() {
        return POLICIES.stream().map(ToolPolicy::name).toList();
    }

    /**
     * Resolves the policy for a callback name, tolerating a transport prefix.
     *
     * @param callbackName the callback's tool-definition name
     * @return the matching policy, or empty when the tool is not allowlisted
     */
    public static Optional<ToolPolicy> find(String callbackName) {
        if (callbackName == null || callbackName.isBlank()) {
            return Optional.empty();
        }
        return POLICIES.stream()
                .filter(policy -> callbackName.equals(policy.name())
                        || callbackName.endsWith("_" + policy.name()))
                .findFirst();
    }
}
