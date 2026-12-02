package com.harmoni.pos.ai.domain.exception;

/**
 * Thrown when a caller tries to use a conversation owned by another user or a
 * different scope.
 */
public class ConversationAccessException extends RuntimeException {

    public ConversationAccessException() {
        super("Conversation does not belong to the authenticated caller");
    }
}
