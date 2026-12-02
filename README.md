# Harmoni POS AI Service

Spring Boot 3.4.8 / Java 21 service hosting the grounded business-intelligence
assistant for the POS Harmoni dashboard.

Port: **8086**. Reached through the gateway at `/api/v1/ai/**`.

## Architecture

Hexagonal (ports and adapters):

```
domain/         caller identity, page context, structured answer, tool trace
application/    port.in use cases, port.out interfaces, agent service
adapter/in/     REST controller and DTOs
adapter/out/    LLM adapter and per-user MCP tool session
config/         composition root (ChatClient wiring, @ConfigurationProperties)
```

The agent service depends only on `port.out` interfaces, so it is unit tested
with Mockito and no Spring context (`GroundedAgentServiceTest`).

## API

| Method | Path | Description |
| --- | --- | --- |
| `POST` | `/api/v1/ai/chat` | Ask a business question; returns a structured, evidence-backed answer |
| `GET` | `/api/v1/ai/conversations/{id}` | Read the owner's conversation history |
| `POST` | `/api/v1/ai/conversations/{id}/context` | Update the page context of a conversation |

The gateway validates the caller JWT and injects `X-Username`, `X-Roles`,
`X-Permissions` and `X-Scopes`. Those headers are the only source of identity and
scope; the page context is informational and never widens access.

## Dependencies

- **MCP POS server via gateway (8080 → 8087)**: order, report, promotion and
  customer tools over MCP SSE. The AI service never calls the menu or order
  services directly.
- **LLM**: Kenari (`https://kenari.id/v1`, model `grok-4-5`) by default;
  set `KENARI_API_KEY` (or `AI_API_KEY`/`AI_BASE_URL`/`AI_MODEL`). Use
  `-Dspring-boot.run.profiles=local` for a local Ollama (`qwen2.5:1.5b`).

## Agent and tools

- Only a read-only allowlist is exposed (`AiToolCatalog`): sales summary, daily
  sales, best sellers, orders, promotions, customer insights and retention
  overview. The model chooses which tool(s) to call.
- `GuardedToolCallback` enforces the required permission, validates arguments,
  strips scope arguments (`brandId`, `chainId`, `storeIds`, `tenantId`) so the
  LLM cannot widen scope, enforces a per-request call budget and per-call timeout,
  and records a `ToolTrace`.
- The answer is parsed into `{answer, insights, evidence, actions, missingData}`.
  Numeric evidence that cannot be traced back to a tool result or the page
  context is dropped. Navigation actions come from a fixed server-side allowlist.
- The page context may carry `deterministicInsights` computed by the dashboard
  (rates, shares and counts over the data already on screen). The prompt treats
  them as authoritative so the model explains them instead of estimating.
- No write, payment or delete tools are exposed in this phase.

## MCP client

Each request opens (or reuses from a bounded, short-TTL cache) a per-user MCP
session.

- `mode: gateway` (default) forwards the caller's JWT to
  `harmoni.mcp.client.gateway-url` (`http://localhost:8080`). The gateway
  re-derives the identity/scope headers, so downstream services enforce the
  caller's brand/chain/store scope.
- `mode: direct` sends the caller headers straight to
  `harmoni.mcp.client.url` (`http://localhost:8087`). Use this for local
  development without the gateway; the `local` profile selects it.

Set `MCP_POS_ENABLED=false` to run without MCP. If the MCP server cannot be
reached, ai-service still starts; POS tools are unavailable for that request and
the agent explains the missing data instead of guessing.

## State

Conversations are short-lived and page-scoped. Each conversation is owned by one
authenticated caller (username + scope snapshot) and keeps a bounded message and
tool-usage history (`harmoni.ai.conversation-*`). A conversation id presented by
another user or a different scope is rejected. If the scope changes, the caller
must start a new conversation. No long-term memory or order/cart state is stored.

## Running

Kenari is the default LLM provider. Export the key and start the service without
the `local` profile:

```bash
export KENARI_API_KEY='your-kenari-key'
mvn spring-boot:run
mvn test
```

Optional overrides: `AI_BASE_URL`, `AI_MODEL`, `AI_API_KEY`,
`AI_MAX_TOOL_CALLS`, `AI_ENABLED`, `AI_TOOLS_ENABLED`, `AI_REQUIRE_CALLER`.
The default LLM is `https://kenari.id/v1` with `grok-4-5`.

### Local Ollama performance

The `local` profile points at Ollama (`http://localhost:11434/v1`), disables MCP
tool calling and relaxes the caller requirement. Ollama on CPU is slow, so keep
the model resident and bound the reply:

```bash
export OLLAMA_KEEP_ALIVE=30m
export AI_MODEL=qwen2.5:3b
```
