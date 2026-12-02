package com.harmoni.pos.ai.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.harmoni.pos.ai.domain.CallerIdentity;
import com.harmoni.pos.ai.domain.ToolTrace;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

/**
 * Decorator around an MCP tool callback that enforces the agent guardrails:
 * permission checks, argument validation, scope-argument stripping, a per-request
 * call budget, a per-call timeout and an execution trace.
 *
 * <p>Scope parameters ({@code brandId}, {@code chainId}, {@code storeIds},
 * {@code tenantId}) are removed from the model's arguments so the LLM can never
 * widen the caller's scope. Downstream services derive the authoritative scope
 * from the forwarded gateway headers.</p>
 *
 * <p>The callback is exposed to the model under the catalog name, without the
 * transport prefix the MCP client adds, so the model and the system prompt use
 * the same tool names. Tool failures are returned as structured tool results
 * instead of exceptions: the model can then explain what data is missing
 * rather than failing the whole request.</p>
 */
@Slf4j
@RequiredArgsConstructor
public class GuardedToolCallback implements ToolCallback {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "ai-tool-call");
        thread.setDaemon(true);
        return thread;
    });

    private static final Set<String> SCOPE_KEYS =
            Set.of("brandId", "chainId", "storeIds", "tenantId", "scopes");

    private static final List<String> DATE_KEYS = List.of("from", "to", "start", "end");

    private static final Pattern ISO_DATE = Pattern.compile(
            "\\d{4}-\\d{2}-\\d{2}(T\\d{2}:\\d{2}(:\\d{2}(\\.\\d+)?)?)?");

    private final ToolCallback delegate;
    private final AiToolCatalog.ToolPolicy policy;
    private final CallerIdentity caller;
    private final ToolTrace trace;
    private final int maxCalls;
    private final Duration timeout;
    private volatile ToolDefinition definition;

    @Override
    public ToolDefinition getToolDefinition() {
        ToolDefinition current = definition;
        if (current == null) {
            ToolDefinition original = delegate.getToolDefinition();
            current = policy.name().equals(original.name())
                    ? original
                    : ToolDefinition.builder()
                            .name(policy.name())
                            .description(original.description())
                            .inputSchema(original.inputSchema())
                            .build();
            definition = current;
        }
        return current;
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return execute(toolInput, null);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        return execute(toolInput, toolContext);
    }

    private String execute(String toolInput, ToolContext toolContext) {
        if (!caller.hasPermission(policy.permission())) {
            log.warn("Caller {} is missing {} required for {}", caller.username(),
                    policy.permission(), policy.name());
            return errorResult("permission_denied",
                    "Permission denied: " + policy.permission() + " is required for " + policy.name());
        }
        if (trace.incrementAndGet() > maxCalls) {
            log.info("Tool-call limit {} reached for {}", maxCalls, policy.name());
            return errorResult("tool_call_limit_reached",
                    "Tool-call limit reached (" + maxCalls + " per request). "
                            + "Answer using the data already retrieved or state what data is missing.");
        }

        long started = System.nanoTime();
        try {
            String sanitized = sanitize(toolInput);
            String result = invoke(sanitized, toolContext);
            trace.record(new ToolTrace.Entry(policy.name(), true,
                    elapsedMillis(started), result));
            return result;
        } catch (RuntimeException error) {
            log.warn("Tool {} failed: {}", policy.name(), error.getMessage());
            trace.record(new ToolTrace.Entry(policy.name(), false,
                    elapsedMillis(started), String.valueOf(error.getMessage())));
            return errorResult("tool_failed", error.getMessage());
        }
    }

    private static String errorResult(String code, String message) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("error", code);
        node.put("message", message == null ? code : message);
        return writeValueAsString(node);
    }

    private String invoke(String toolInput, ToolContext toolContext) {
        CompletableFuture<String> future = CompletableFuture.supplyAsync(
                () -> toolContext == null
                        ? delegate.call(toolInput)
                        : delegate.call(toolInput, toolContext),
                EXECUTOR);
        try {
            return future.get(timeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeoutError) {
            future.cancel(true);
            throw new IllegalStateException("Tool " + policy.name() + " timed out");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Tool " + policy.name() + " was interrupted");
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException("Tool " + policy.name() + " failed", cause);
        }
    }

    private Duration timeout() {
        return timeout == null ? Duration.ofSeconds(30) : timeout;
    }

    private String sanitize(String toolInput) {
        if (toolInput == null || toolInput.isBlank()) {
            return toolInput;
        }
        JsonNode parsed;
        try {
            parsed = MAPPER.readTree(toolInput);
        } catch (Exception error) {
            throw new IllegalArgumentException("Invalid tool arguments", error);
        }
        if (!(parsed instanceof ObjectNode arguments)) {
            return writeValueAsString(parsed);
        }
        SCOPE_KEYS.forEach(arguments::remove);
        for (String key : DATE_KEYS) {
            JsonNode value = arguments.get(key);
            if (value != null && !value.isNull()) {
                String text = value.asText("");
                if (!text.isBlank() && !ISO_DATE.matcher(text).matches()) {
                    throw new IllegalArgumentException(
                            "Invalid " + key + " date: expected ISO date or date-time");
                }
            }
        }
        return writeValueAsString(arguments);
    }

    private static String writeValueAsString(JsonNode node) {
        try {
            return MAPPER.writeValueAsString(node);
        } catch (Exception error) {
            throw new IllegalArgumentException("Invalid tool arguments", error);
        }
    }

    private static long elapsedMillis(long started) {
        return (System.nanoTime() - started) / 1_000_000L;
    }
}
