package com.harmoni.pos.ai.application.service;

import com.harmoni.pos.ai.domain.CallerIdentity;
import com.harmoni.pos.ai.domain.ToolTrace;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class GuardedToolCallbackTest {

    private static final AiToolCatalog.ToolPolicy POLICY =
            new AiToolCatalog.ToolPolicy("pos_get_sales_summary", "report:view");

    @Test
    void returnsPermissionErrorWithoutInvokingTool() {
        CallerIdentity caller = new CallerIdentity("kasir", "", "order:view", "STORE:1");
        RecordingTool tool = new RecordingTool();
        GuardedToolCallback callback = callback(caller, new ToolTrace(), 3, tool);

        String result = callback.call("{}");

        assertThat(result).contains("permission_denied").contains("report:view");
        assertThat(tool.lastInput).isNull();
    }

    @Test
    void enforcesPerRequestCallBudget() {
        CallerIdentity caller = new CallerIdentity("kasir", "", "report:view", "STORE:1");
        ToolTrace trace = new ToolTrace();
        GuardedToolCallback callback = callback(caller, trace, 1, new RecordingTool());

        assertThat(callback.call("{}")).contains("4850000");
        assertThat(callback.call("{}")).contains("tool_call_limit_reached");
        assertThat(trace.entries()).hasSize(1);
    }

    @Test
    void exposesCatalogNameWithoutTransportPrefix() {
        GuardedToolCallback callback = callback(
                new CallerIdentity("kasir", "", "report:view", "STORE:1"),
                new ToolTrace(), 3, new RecordingTool("JavaSDKMCPClient_pos_get_sales_summary"));

        assertThat(callback.getToolDefinition().name()).isEqualTo("pos_get_sales_summary");
    }

    @Test
    void stripsScopeArgumentsBeforeInvokingTool() {
        CallerIdentity caller = new CallerIdentity("kasir", "", "report:view", "STORE:1");
        RecordingTool tool = new RecordingTool();
        GuardedToolCallback callback = callback(caller, new ToolTrace(), 3, tool);

        callback.call("{\"from\":\"2026-12-01\",\"to\":\"2026-12-01\",\"brandId\":9,\"storeIds\":[1]}");

        assertThat(tool.lastInput).doesNotContain("brandId", "storeIds");
        assertThat(tool.lastInput).contains("2026-12-01");
    }

    @Test
    void returnsErrorForInvalidDateArguments() {
        CallerIdentity caller = new CallerIdentity("kasir", "", "report:view", "STORE:1");
        RecordingTool tool = new RecordingTool();
        GuardedToolCallback callback = callback(caller, new ToolTrace(), 3, tool);

        String result = callback.call("{\"from\":\"01/12/2026\"}");

        assertThat(result).contains("tool_failed").contains("from");
        assertThat(tool.lastInput).isNull();
    }

    @Test
    void returnsErrorWhenToolFails() {
        CallerIdentity caller = new CallerIdentity("kasir", "", "report:view", "STORE:1");
        ToolTrace trace = new ToolTrace();
        GuardedToolCallback callback = callback(caller, trace, 3, new FailingTool());

        String result = callback.call("{}");

        assertThat(result).contains("tool_failed").contains("boom");
        assertThat(trace.entries()).hasSize(1);
        assertThat(trace.entries().get(0).ok()).isFalse();
        assertThat(trace.groundingText()).isEmpty();
    }

    @Test
    void recordsSuccessfulTraceEntry() {
        CallerIdentity caller = new CallerIdentity("kasir", "", "report:view", "STORE:1");
        ToolTrace trace = new ToolTrace();
        GuardedToolCallback callback = callback(caller, trace, 3, new RecordingTool());

        String result = callback.call("{\"from\":\"2026-12-01\"}");

        assertThat(result).contains("4850000");
        assertThat(trace.entries()).hasSize(1);
        assertThat(trace.entries().get(0).ok()).isTrue();
        assertThat(trace.groundingText()).contains("4850000");
    }

    private static GuardedToolCallback callback(CallerIdentity caller, ToolTrace trace,
                                                int maxCalls, ToolCallback delegate) {
        return new GuardedToolCallback(delegate, POLICY, caller, trace, maxCalls, Duration.ofSeconds(5));
    }

    private static final class RecordingTool implements ToolCallback {

        private final String name;

        private String lastInput;

        private RecordingTool() {
            this("pos_get_sales_summary");
        }

        private RecordingTool(String name) {
            this.name = name;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                    .name(name)
                    .description("test")
                    .inputSchema("{}")
                    .build();
        }

        @Override
        public String call(String toolInput) {
            this.lastInput = toolInput;
            return "{\"totalRevenue\":4850000}";
        }
    }

    private static final class FailingTool implements ToolCallback {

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
            throw new IllegalStateException("boom");
        }
    }
}
