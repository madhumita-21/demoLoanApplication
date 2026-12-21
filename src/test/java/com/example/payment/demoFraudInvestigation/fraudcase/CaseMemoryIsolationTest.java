package com.example.payment.demoFraudInvestigation.fraudcase;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.payment.demoFraudInvestigation.fraudcase.application.CaseMemoryService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.UserMessage;

class CaseMemoryIsolationTest {

    @Test
    void memoryServiceKeepsCasesSeparate() {
        CaseMemoryService memory = new CaseMemoryService(10, Duration.ofHours(1), TestKit.CLOCK);
        memory.add("CASE-A", List.of(new UserMessage("The customer's pet is called Zorblax")));
        assertThat(memory.get("CASE-A")).hasSize(1);
        assertThat(memory.get("CASE-B")).isEmpty();
    }

    @Test
    void t08_factFromCaseAIsNotPresentInPromptForCaseB() {
        CaseMemoryService memory = new CaseMemoryService(10, Duration.ofHours(1), TestKit.CLOCK);
        StubChatModel model = new StubChatModel(p -> "ok");
        ChatClient client = ChatClient.builder(model).build();
        ask(client, memory, "CASE-A", "Remember: the pet is called Zorblax");
        ask(client, memory, "CASE-B", "What is the pet called?");
        String promptA2 = ask(client, memory, "CASE-A", "What is the pet called?");
        String promptB = model.prompts.get(1).getContents();
        assertThat(promptB).doesNotContain("Zorblax");
        assertThat(promptA2).contains("Zorblax");
    }

    private String ask(ChatClient client, ChatMemory memory, String caseId, String question) {
        client.prompt().user(question).advisors(MessageChatMemoryAdvisor.builder(memory).build())
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, caseId)).call().content();
        return memory.get(caseId).toString();
    }

    @Test
    void retentionExpiresOldConversations() {
        Instant[] now = {Instant.parse("2026-03-01T10:00:00Z")};
        Clock clock = new Clock() {
            public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            public Clock withZone(java.time.ZoneId z) { return this; }
            public Instant instant() { return now[0]; }
        };
        CaseMemoryService memory = new CaseMemoryService(10, Duration.ofHours(1), clock);
        memory.add("CASE-A", List.of(new UserMessage("fact")));
        now[0] = now[0].plus(Duration.ofHours(2));
        assertThat(memory.get("CASE-A")).isEmpty();
    }

    @Test
    void windowLimitsStoredMessages() {
        CaseMemoryService memory = new CaseMemoryService(3, Duration.ofHours(1), TestKit.CLOCK);
        for (int i = 0; i < 10; i++) memory.add("CASE-A", List.of(new UserMessage("m" + i)));
        assertThat(memory.get("CASE-A")).hasSizeLessThanOrEqualTo(3);
    }
}
