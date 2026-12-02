package com.harmoni.pos.ai.adapter.out.mcp;

import com.harmoni.pos.ai.application.port.out.ToolProviderPort;
import com.harmoni.pos.ai.application.service.AiToolCatalog;
import com.harmoni.pos.ai.application.service.GuardedToolCallback;
import com.harmoni.pos.ai.config.AiProperties;
import com.harmoni.pos.ai.config.PosMcpClientProperties;
import com.harmoni.pos.ai.domain.CallerIdentity;
import com.harmoni.pos.ai.domain.ToolTrace;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Opens a per-user MCP session so downstream services enforce the caller's own
 * brand/chain/store scope. In gateway mode the caller's JWT is sent to the
 * gateway, which re-derives the trusted identity headers before forwarding to
 * mcp-pos-server. In direct mode (local development) the caller headers are sent
 * directly to the MCP server.
 *
 * <p>Sessions are cached per identity for a short TTL and bounded in size so a
 * burst of users cannot exhaust connections.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class McpToolSessionFactory implements ToolProviderPort {

    private static final String GATEWAY = "gateway";

    private final PosMcpClientProperties properties;
    private final AiProperties aiProperties;

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    @Override
    public List<ToolCallback> callbacks(CallerIdentity caller, String bearerToken, ToolTrace trace) {
        if (!properties.isEnabled()) {
            return List.of();
        }
        String token = bearerToken == null ? "" : bearerToken.trim();
        boolean gateway = GATEWAY.equalsIgnoreCase(properties.getMode());
        if (gateway && token.isBlank()) {
            log.warn("No caller JWT is available for the MCP session; POS tools are unavailable");
            return List.of();
        }

        McpSyncClient client = session(gateway, token, caller);
        if (client == null) {
            return List.of();
        }
        List<ToolCallback> callbacks = new ArrayList<>();
        for (ToolCallback callback : new SyncMcpToolCallbackProvider(client).getToolCallbacks()) {
            Optional<AiToolCatalog.ToolPolicy> policy =
                    AiToolCatalog.find(callback.getToolDefinition().name());
            if (policy.isEmpty() || !caller.hasPermission(policy.get().permission())) {
                continue;
            }
            callbacks.add(new GuardedToolCallback(callback, policy.get(), caller, trace,
                    aiProperties.getMaxToolCalls(), aiProperties.getToolTimeout()));
        }
        return callbacks;
    }

    private McpSyncClient session(boolean gateway, String token, CallerIdentity caller) {
        String key = gateway ? "g:" + hash(token) : "direct";
        Session cached = sessions.get(key);
        if (cached != null && !cached.expired(properties.getSessionTtl())) {
            return cached.client();
        }
        synchronized (this) {
            cached = sessions.get(key);
            if (cached != null && !cached.expired(properties.getSessionTtl())) {
                return cached.client();
            }
            evictExpired();
            return create(key, gateway, token, caller);
        }
    }

    private McpSyncClient create(String key, boolean gateway, String token, CallerIdentity caller) {
        String baseUrl = gateway ? properties.getGatewayUrl() : properties.getUrl();
        HttpClientSseClientTransport.Builder builder = HttpClientSseClientTransport
                .builder(baseUrl)
                .sseEndpoint(properties.getSseEndpoint())
                .customizeRequest(request -> header(request, gateway, token, caller));
        McpSyncClient client = McpClient.sync(builder.build())
                .requestTimeout(properties.getRequestTimeout())
                .build();
        try {
            client.initialize();
        } catch (RuntimeException error) {
            log.warn("Could not open MCP session at {}: {}", baseUrl, rootMessage(error));
            safeClose(client);
            return null;
        }
        while (sessions.size() >= Math.max(1, properties.getSessionMax())) {
            evictOldest();
        }
        sessions.put(key, new Session(client, Instant.now()));
        return client;
    }

    private void header(HttpRequest.Builder request, boolean gateway, String token, CallerIdentity caller) {
        if (gateway) {
            request.header("Authorization", "Bearer " + token);
            return;
        }
        header(request, "X-Username", caller.username());
        header(request, "X-Roles", caller.roles());
        header(request, "X-Permissions", caller.permissions());
        header(request, "X-Scopes", caller.scopes());
    }

    private void evictExpired() {
        Instant now = Instant.now();
        sessions.entrySet().removeIf(entry -> {
            boolean expired = entry.getValue().expired(properties.getSessionTtl());
            if (expired) {
                safeClose(entry.getValue().client());
            }
            return expired;
        });
    }

    private void evictOldest() {
        sessions.entrySet().stream()
                .min(Comparator.comparing(entry -> entry.getValue().createdAt()))
                .ifPresent(entry -> {
                    Session removed = sessions.remove(entry.getKey());
                    if (removed != null) {
                        safeClose(removed.client());
                    }
                });
    }

    private static void header(HttpRequest.Builder request, String name, String value) {
        if (value != null && !value.isBlank()) {
            request.header(name, value);
        }
    }

    private static String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (Exception error) {
            return Integer.toHexString(token.hashCode());
        }
    }

    private static String rootMessage(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }

    private static void safeClose(McpSyncClient client) {
        try {
            client.closeGracefully();
        } catch (RuntimeException error) {
            log.debug("Could not close MCP client: {}", error.getMessage());
        }
    }

    @PreDestroy
    void shutdown() {
        sessions.values().forEach(session -> safeClose(session.client()));
        sessions.clear();
    }

    private record Session(McpSyncClient client, Instant createdAt) {
        boolean expired(Duration ttl) {
            return Duration.between(createdAt, Instant.now()).compareTo(ttl) >= 0;
        }
    }
}
