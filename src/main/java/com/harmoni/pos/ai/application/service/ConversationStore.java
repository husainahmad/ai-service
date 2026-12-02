package com.harmoni.pos.ai.application.service;

import com.harmoni.pos.ai.config.AiProperties;
import com.harmoni.pos.ai.domain.AiPageContext;
import com.harmoni.pos.ai.domain.CallerIdentity;
import com.harmoni.pos.ai.domain.Conversation;
import com.harmoni.pos.ai.domain.exception.ConversationAccessException;
import com.harmoni.pos.ai.domain.exception.ConversationNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory store for short-lived conversations. A conversation is owned by one
 * authenticated caller (username + scope snapshot); a conversation id supplied by
 * another user or a different scope is rejected. No long-term memory is kept.
 */
@Component
@RequiredArgsConstructor
public class ConversationStore {

    private final AiProperties properties;
    private final Map<String, Conversation> conversations = new ConcurrentHashMap<>();

    /**
     * Resolves the conversation for a chat turn. A blank or unknown id starts a
     * fresh conversation; an existing id is reused only by its owner.
     *
     * @param conversationId the requested id, may be blank
     * @param caller         the authenticated caller
     * @param context        the current page context
     * @return the conversation to use
     */
    public Conversation resolve(String conversationId, CallerIdentity caller, AiPageContext context) {
        prune();
        if (conversationId != null && !conversationId.isBlank()) {
            Conversation existing = conversations.get(conversationId);
            if (existing != null) {
                requireOwner(existing, caller);
                return existing;
            }
        }
        Conversation created = new Conversation(UUID.randomUUID().toString(),
                caller.username(), caller.scopes(), context == null ? "unknown" : context.page());
        conversations.put(created.id(), created);
        enforceMax();
        return created;
    }

    /**
     * Loads an existing conversation for its owner.
     *
     * @param conversationId the conversation id
     * @param caller         the authenticated caller
     * @return the conversation
     */
    public Conversation require(String conversationId, CallerIdentity caller) {
        prune();
        Conversation conversation = conversationId == null ? null : conversations.get(conversationId);
        if (conversation == null) {
            throw new ConversationNotFoundException(conversationId);
        }
        requireOwner(conversation, caller);
        return conversation;
    }

    /**
     * Updates the stored page context for an existing conversation.
     *
     * @param conversationId the conversation id
     * @param caller         the authenticated caller
     * @param context        the new page context
     */
    public void updateContext(String conversationId, CallerIdentity caller, AiPageContext context) {
        require(conversationId, caller).updateContext(context);
    }

    private void requireOwner(Conversation conversation, CallerIdentity caller) {
        if (!conversation.ownedBy(caller)) {
            throw new ConversationAccessException();
        }
    }

    private void prune() {
        Duration ttl = properties.getConversationTtl();
        Instant cutoff = Instant.now().minus(ttl);
        conversations.entrySet().removeIf(entry -> entry.getValue().updatedAt().isBefore(cutoff));
    }

    private void enforceMax() {
        int max = Math.max(1, properties.getConversationMax());
        while (conversations.size() > max) {
            conversations.values().stream()
                    .min(Comparator.comparing(Conversation::updatedAt))
                    .ifPresent(conversation -> conversations.remove(conversation.id()));
        }
    }
}
