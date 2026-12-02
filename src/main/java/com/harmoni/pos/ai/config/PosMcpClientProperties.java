package com.harmoni.pos.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@Data
@ConfigurationProperties(prefix = "harmoni.mcp.client")
public class PosMcpClientProperties {

    /** Direct MCP server URL, used by direct mode. */
    private String url = "http://localhost:8087";

    private String sseEndpoint = "/api/v1/mcp/sse";

    private boolean enabled = true;

    private Duration requestTimeout = Duration.ofSeconds(30);

    /** Session mode: {@code gateway} forwards the caller JWT, {@code direct} sends caller headers. */
    private String mode = "gateway";

    /** Gateway base URL used in gateway mode. */
    private String gatewayUrl = "http://localhost:8080";

    /** How long a cached per-user MCP session is reused. */
    private Duration sessionTtl = Duration.ofMinutes(5);

    /** Maximum number of cached per-user MCP sessions. */
    private int sessionMax = 32;
}
