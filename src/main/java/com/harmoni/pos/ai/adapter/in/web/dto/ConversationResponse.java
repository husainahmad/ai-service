package com.harmoni.pos.ai.adapter.in.web.dto;

import com.harmoni.pos.ai.domain.Conversation;

import java.time.Instant;
import java.util.List;

/**
 * Read model for a conversation history. It never includes other users' data.
 */
public record ConversationResponse(
        String conversationId,
        String page,
        Instant createdAt,
        Instant updatedAt,
        List<Message> messages) {

    public static ConversationResponse from(Conversation conversation) {
        return new ConversationResponse(
                conversation.id(),
                conversation.page(),
                conversation.createdAt(),
                conversation.updatedAt(),
                conversation.messages().stream().map(Message::from).toList());
    }

    public record Message(String role, String content, Instant timestamp, List<Tool> tools) {
        static Message from(Conversation.Message message) {
            return new Message(message.role().name(), message.content(), message.timestamp(),
                    message.tools().stream()
                            .map(tool -> new Tool(tool.name(), tool.durationMs(), tool.ok()))
                            .toList());
        }
    }

    public record Tool(String name, long durationMs, boolean ok) {
    }
}
