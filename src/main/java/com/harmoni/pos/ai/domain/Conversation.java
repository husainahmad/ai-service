package com.harmoni.pos.ai.domain;

import java.time.Instant;
import java.util.LinkedList;
import java.util.List;

/**
 * A short-lived, page-scoped conversation. It is owned by one authenticated
 * caller (username + scopes snapshot) and keeps a bounded history of messages
 * and tool executions. It is never shared across users or scopes.
 */
public final class Conversation {

    public enum Role {
        USER,
        ASSISTANT
    }

    public record Message(Role role, String content, Instant timestamp,
                          List<AiAnswer.ToolUsage> tools) {
    }

    private final String id;
    private final String username;
    private final String scopes;
    private final Instant createdAt;
    private final LinkedList<Message> messages = new LinkedList<>();

    private String page;
    private Instant updatedAt;

    public Conversation(String id, String username, String scopes, String page) {
        this.id = id;
        this.username = username;
        this.scopes = scopes == null ? "" : scopes;
        this.page = page;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public String id() {
        return id;
    }

    public String username() {
        return username;
    }

    public String page() {
        return page;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public synchronized Instant updatedAt() {
        return updatedAt;
    }

    public synchronized List<Message> messages() {
        return List.copyOf(messages);
    }

    /**
     * @param caller the current caller
     * @return true when the caller owns this conversation and its scope is unchanged
     */
    public boolean ownedBy(CallerIdentity caller) {
        if (caller == null || caller.username() == null) {
            return false;
        }
        return username.equals(caller.username()) && scopes.equals(caller.scopes());
    }

    public synchronized void append(Role role, String content, List<AiAnswer.ToolUsage> tools,
                                    int maxMessages) {
        messages.add(new Message(role, content == null ? "" : content, Instant.now(),
                tools == null ? List.of() : List.copyOf(tools)));
        while (messages.size() > Math.max(1, maxMessages)) {
            messages.removeFirst();
        }
        updatedAt = Instant.now();
    }

    public synchronized void updateContext(AiPageContext context) {
        if (context != null && context.page() != null && !context.page().isBlank()) {
            page = context.page();
            updatedAt = Instant.now();
        }
    }

    /**
     * @param maxMessages how many recent messages to include
     * @return a compact, untrusted transcript for the model prompt
     */
    public synchronized String history(int maxMessages) {
        int limit = Math.max(1, maxMessages);
        int from = Math.max(0, messages.size() - limit);
        List<Message> recent = messages.subList(from, messages.size());
        if (recent.isEmpty()) {
            return "";
        }
        StringBuilder history = new StringBuilder();
        for (Message message : recent) {
            String content = message.content();
            if (content.length() > 1000) {
                content = content.substring(0, 1000) + "...";
            }
            history.append(message.role() == Role.USER ? "User: " : "Assistant: ")
                    .append(content).append('\n');
        }
        return history.toString().trim();
    }
}
