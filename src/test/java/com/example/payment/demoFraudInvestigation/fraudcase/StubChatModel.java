package com.example.payment.demoFraudInvestigation.fraudcase;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/** Offline stand-in for a live model; records every prompt it receives. */
public class StubChatModel implements ChatModel {
    public final List<Prompt> prompts = new ArrayList<>();
    private final Function<Prompt, String> handler;

    public StubChatModel(Function<Prompt, String> handler) {
        this.handler = handler;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        return new ChatResponse(List.of(new Generation(new AssistantMessage(handler.apply(prompt)))));
    }
}
