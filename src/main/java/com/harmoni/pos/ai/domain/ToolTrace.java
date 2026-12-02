package com.harmoni.pos.ai.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * Request-scoped record of MCP tool executions. Used to enforce the per-request
 * call budget and to ground the evidence returned to the dashboard: every
 * numeric evidence item must be traceable to a tool result or the page context.
 */
public final class ToolTrace {

    private final List<Entry> entries = Collections.synchronizedList(new ArrayList<>());
    private final AtomicInteger calls = new AtomicInteger();

    public int incrementAndGet() {
        return calls.incrementAndGet();
    }

    public int callCount() {
        return calls.get();
    }

    public void record(Entry entry) {
        if (entry != null) {
            entries.add(entry);
        }
    }

    public List<Entry> entries() {
        synchronized (entries) {
            return List.copyOf(entries);
        }
    }

    /**
     * @return the concatenated successful tool results, used for grounding checks
     */
    public String groundingText() {
        return entries().stream()
                .filter(Entry::ok)
                .map(Entry::result)
                .collect(Collectors.joining("\n"));
    }

    public record Entry(String name, boolean ok, long durationMs, String result) {
    }
}
