package com.example.payment.demoFraudInvestigation.fraudcase.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.Message;

/** Case-scoped chat memory: the conversation id IS the caseId, with a message window and a retention period. */
public class CaseMemoryService implements ChatMemory {
    private final ChatMemory delegate;
    private final Duration retention;
    private final Clock clock;
    private final Map<String, Instant> lastAccess = new ConcurrentHashMap<>();

    public CaseMemoryService(int windowSize, Duration retention, Clock clock) {
        this.delegate = MessageWindowChatMemory.builder().chatMemoryRepository(new InMemoryChatMemoryRepository()).maxMessages(windowSize).build();
        this.retention = retention;
        this.clock = clock;
    }

    private void expire(String caseId) {
        Instant last = lastAccess.get(caseId);
        if (last != null && last.plus(retention).isBefore(clock.instant())) {
            delegate.clear(caseId);
            lastAccess.remove(caseId);
        }
    }

    @Override
    public void add(String caseId, List<Message> messages) {
        expire(caseId);
        delegate.add(caseId, messages);
        lastAccess.put(caseId, clock.instant());
    }

    @Override
    public List<Message> get(String caseId) {
        expire(caseId);
        return delegate.get(caseId);
    }

    @Override
    public void clear(String caseId) {
        delegate.clear(caseId);
        lastAccess.remove(caseId);
    }
}
