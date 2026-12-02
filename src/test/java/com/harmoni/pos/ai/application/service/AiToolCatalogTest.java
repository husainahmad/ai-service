package com.harmoni.pos.ai.application.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiToolCatalogTest {

    @Test
    void exposesOnlyTheAllowlistedReadTools() {
        assertThat(AiToolCatalog.names()).containsExactly(
                "pos_get_sales_summary",
                "pos_get_daily_sales",
                "pos_get_best_sellers",
                "pos_list_orders",
                "pos_list_promotions",
                "pos_get_customer_insights",
                "pos_get_retention_overview");
    }

    @Test
    void matchesNamesWithTransportPrefix() {
        assertThat(AiToolCatalog.find("JavaSDKMCPClient_pos_list_orders"))
                .hasValueSatisfying(policy -> {
                    assertThat(policy.name()).isEqualTo("pos_list_orders");
                    assertThat(policy.permission()).isEqualTo("order:view");
                });
    }

    @Test
    void unknownToolIsNotAllowlisted() {
        assertThat(AiToolCatalog.find("pos_void_order")).isEmpty();
        assertThat(AiToolCatalog.find("pos_pay_order")).isEmpty();
        assertThat(AiToolCatalog.find(null)).isEmpty();
    }

    @Test
    void requiresTheExpectedPermissionPerTool() {
        assertThat(AiToolCatalog.find("pos_get_sales_summary"))
                .hasValueSatisfying(policy -> assertThat(policy.permission()).isEqualTo("report:view"));
        assertThat(AiToolCatalog.find("pos_list_promotions"))
                .hasValueSatisfying(policy -> assertThat(policy.permission()).isEqualTo("menu:view"));
        assertThat(AiToolCatalog.find("pos_get_customer_insights"))
                .hasValueSatisfying(policy -> assertThat(policy.permission()).isEqualTo("customer:read"));
    }
}
