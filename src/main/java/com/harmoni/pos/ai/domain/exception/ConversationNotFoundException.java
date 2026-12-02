package com.harmoni.pos.ai.domain.exception;

/**
 * Thrown when a conversation id is unknown or has expired.
 */
public class ConversationNotFoundException extends RuntimeException {

    public ConversationNotFoundException(String conversationId) {
        super("Conversation not found: " + conversationId);
    }
}
