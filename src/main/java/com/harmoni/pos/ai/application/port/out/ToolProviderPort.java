package com.harmoni.pos.ai.application.port.out;

import com.harmoni.pos.ai.domain.CallerIdentity;
import com.harmoni.pos.ai.domain.ToolTrace;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;

/**
 * Supplies the MCP tool callbacks available to one caller request. Implementations
 * open a per-user MCP session carrying the caller identity so downstream services
 * enforce the caller's brand/chain/store scope.
 */
public interface ToolProviderPort {

    /**
     * @param caller      the authenticated caller
     * @param bearerToken the caller's JWT used to authenticate to the gateway/MCP
     * @param trace       request-scoped execution trace
     * @return the guarded, allowlisted tool callbacks for this request
     */
    List<ToolCallback> callbacks(CallerIdentity caller, String bearerToken, ToolTrace trace);
}
