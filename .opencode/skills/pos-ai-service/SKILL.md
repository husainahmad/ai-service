---
name: pos-ai-service
description: Use when editing the POS Harmoni AI service, dashboard page assistant, stateless chat summary endpoint, MCP client configuration, LLM provider/model settings, page-context grounding, or AI response safety rules.
---

# POS AI Service

## Role

Spring Boot service for the per-page dashboard AI assistant. Port `8086`; gateway route
`/api/v1/ai/**`. It is stateless and owns no database. It obtains POS data only through MCP tools.

Pair with `pos-platform` for the AI/MCP trust boundary.

## Architecture

Hexagonal (ports and adapters):

```text
application/    # use cases, ports, services (no framework I/O)
adapter/in/     # REST controllers
adapter/out/    # LLM adapter
config/         # ChatClient wiring and configuration properties
```

## Build and run

There is no Maven wrapper in this repo.

```bash
mvn test
mvn spring-boot:run
```

For local Ollama run with the `local` profile.

## Contracts and invariants

- The assistant is **stateless**: page context is supplied on every request; no conversation memory.
- No datasource and no direct calls to menu/order/customer.
- POS operations go through the MCP server over SSE.
- MCP may be direct in local development or through the gateway with a JWT.
- The LLM is never authoritative for prices, orders, customers, or reports.
- Do not invent business data; if MCP results are missing, say so.
- Do not expose customer PII.
- The assistant answers within the supplied page context.

## Workflows

### Change the dashboard summary assistant

1. Inspect the inbound controller, application service, prompt construction, and MCP client.
2. Keep the request/response contract stable unless dashboard clients are updated.
3. Keep page context explicit and avoid hidden server-side session state.
4. Add tests for grounding, missing MCP data, and malformed requests.

### Change MCP connection or identity

1. Update configuration properties, not hardcoded values.
2. Preserve the direct vs gateway modes and token/header behavior.
3. Do not commit API keys or tokens.
4. Verify startup when MCP is unreachable (`MCP_POS_ENABLED=false` remains usable).
5. Coordinate with `pos-mcp-server` if tool names or schemas change.

### Change LLM provider/model

1. Use environment/configuration overrides.
2. Keep the default documented and reproducible.
3. Verify tool-calling behavior and failure handling.
4. Do not log prompts containing customer data.

## Pitfalls

- Do not add a database or cache of conversation state.
- Do not call domain services directly, bypassing MCP.
- Do not let the model fabricate report values or customer details.
- Do not broaden MCP identity permissions without review.
- Do not hardcode API keys, base URLs, or model names in business code.

## Verification

- `mvn test`
- Start with MCP enabled and call `/api/v1/ai/dashboard/summary-chat`.
- Test with MCP unavailable and confirm graceful degradation.
- Verify no sensitive data appears in logs or responses.
