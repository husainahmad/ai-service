package com.harmoni.pos.ai.application.service;

import com.harmoni.pos.ai.config.AiProperties;
import com.harmoni.pos.ai.domain.AiPageContext;
import com.harmoni.pos.ai.domain.CallerIdentity;
import com.harmoni.pos.ai.domain.Conversation;
import com.harmoni.pos.ai.domain.exception.ConversationAccessException;
import com.harmoni.pos.ai.domain.exception.ConversationNotFoundException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConversationStoreTest {

    private static final CallerIdentity CALLER =
            new CallerIdentity("Kasir1", "CASHIER", "report:view", "STORE:1");

    private final AiProperties properties = new AiProperties();
    private final ConversationStore store = new ConversationStore(properties);

    @Test
    void resolveCreatesNewConversationOwnedByCaller() {
        Conversation conversation = store.resolve(null, CALLER, context("dashboard"));

        assertThat(conversation.id()).isNotBlank();
        assertThat(conversation.username()).isEqualTo("Kasir1");
        assertThat(conversation.ownedBy(CALLER)).isTrue();
    }

    @Test
    void resolveReusesExistingOwnedConversation() {
        Conversation first = store.resolve(null, CALLER, context("dashboard"));

        Conversation second = store.resolve(first.id(), CALLER, context("reports"));

        assertThat(second.id()).isEqualTo(first.id());
    }

    @Test
    void resolveRejectsAnotherUser() {
        Conversation conversation = store.resolve(null, CALLER, context("dashboard"));
        CallerIdentity other = new CallerIdentity("Kasir2", "CASHIER", "report:view", "STORE:1");

        assertThatThrownBy(() -> store.resolve(conversation.id(), other, context("dashboard")))
                .isInstanceOf(ConversationAccessException.class);
    }

    @Test
    void resolveRejectsChangedScope() {
        Conversation conversation = store.resolve(null, CALLER, context("dashboard"));
        CallerIdentity otherScope = new CallerIdentity("Kasir1", "CASHIER", "report:view", "STORE:2");

        assertThatThrownBy(() -> store.resolve(conversation.id(), otherScope, context("dashboard")))
                .isInstanceOf(ConversationAccessException.class);
    }

    @Test
    void requireRejectsUnknownConversation() {
        assertThatThrownBy(() -> store.require("missing", CALLER))
                .isInstanceOf(ConversationNotFoundException.class);
    }

    @Test
    void historyKeepsOnlyRecentMessages() {
        Conversation conversation = store.resolve(null, CALLER, context("dashboard"));
        conversation.append(Conversation.Role.USER, "one", List.of(), 2);
        conversation.append(Conversation.Role.ASSISTANT, "two", List.of(), 2);
        conversation.append(Conversation.Role.USER, "three", List.of(), 2);

        assertThat(conversation.messages()).hasSize(2);
        assertThat(conversation.history(6)).contains("two", "three").doesNotContain("one");
    }

    @Test
    void updateContextChangesPage() {
        Conversation conversation = store.resolve(null, CALLER, context("dashboard"));

        store.updateContext(conversation.id(), CALLER, context("promotions"));

        assertThat(store.require(conversation.id(), CALLER).page()).isEqualTo("promotions");
    }

    private static AiPageContext context(String page) {
        return new AiPageContext(page, page, null, Map.of(), Map.of(), null, List.of());
    }
}
