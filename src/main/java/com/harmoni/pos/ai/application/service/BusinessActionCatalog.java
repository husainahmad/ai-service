package com.harmoni.pos.ai.application.service;

import com.harmoni.pos.ai.domain.AiAnswer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds navigation actions from a fixed allowlist. Actions are never taken from
 * the model output, so the LLM cannot emit arbitrary URLs or executable actions.
 */
public final class BusinessActionCatalog {

    private static final String NAVIGATION = "NAVIGATION";

    private static final Set<String> ALLOWED_ROUTES =
            Set.of("/", "/report", "/product", "/promotion", "/category", "/customers");

    private static final Map<String, List<AiAnswer.Action>> BY_PAGE = Map.of(
            "dashboard", List.of(
                    new AiAnswer.Action("Open Sales Report", NAVIGATION, "/report"),
                    new AiAnswer.Action("Open Promotions", NAVIGATION, "/promotion")),
            "reports", List.of(
                    new AiAnswer.Action("Open Dashboard", NAVIGATION, "/"),
                    new AiAnswer.Action("Open Promotions", NAVIGATION, "/promotion")),
            "products", List.of(
                    new AiAnswer.Action("Open Sales Report", NAVIGATION, "/report"),
                    new AiAnswer.Action("Open Product Catalogue", NAVIGATION, "/product")),
            "promotions", List.of(
                    new AiAnswer.Action("Open Promotions", NAVIGATION, "/promotion"),
                    new AiAnswer.Action("Open Sales Report", NAVIGATION, "/report")),
            "customers", List.of(
                    new AiAnswer.Action("Open Customers", NAVIGATION, "/customers"),
                    new AiAnswer.Action("Open Sales Report", NAVIGATION, "/report")));

    private BusinessActionCatalog() {
    }

    /**
     * @param page the current page id
     * @return safe navigation actions for the page, never empty
     */
    public static List<AiAnswer.Action> actionsFor(String page) {
        List<AiAnswer.Action> actions = BY_PAGE.getOrDefault(
                page == null ? "" : page.trim(),
                List.of(new AiAnswer.Action("Open Dashboard", NAVIGATION, "/")));
        List<AiAnswer.Action> validated = new ArrayList<>();
        for (AiAnswer.Action action : actions) {
            if (ALLOWED_ROUTES.contains(action.route())) {
                validated.add(action);
            }
        }
        return List.copyOf(validated);
    }
}
