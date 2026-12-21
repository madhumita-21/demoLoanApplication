package com.example.payment.demoFraudInvestigation.fraudcase.application;

import com.example.payment.demoFraudInvestigation.fraudcase.agent.SpringAiFraudCaseAgent;
import com.example.payment.demoFraudInvestigation.fraudcase.api.ApiModels.ChatResponse;
import com.example.payment.demoFraudInvestigation.fraudcase.config.CapstoneProperties;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.PolicyRetrieval;
import com.example.payment.demoFraudInvestigation.fraudcase.knowledge.PolicyKnowledgeService;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.DeterministicEvidenceSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

/** Case-scoped follow-up chat. The conversation id is always the caseId, so memory never crosses cases. */
public class CaseChatService {
    private static final Logger log = LoggerFactory.getLogger(CaseChatService.class);
    private final ChatClient chatClient;
    private final ChatMemory memory;
    private final FraudCaseService cases;
    private final PolicyKnowledgeService policy;
    private final AuditService audit;
    private final CapstoneProperties props;
    private final Resource systemPrompt = new ClassPathResource("prompts/case-chat-system.st");

    public CaseChatService(ChatClient chatClient, ChatMemory memory, FraudCaseService cases, PolicyKnowledgeService policy,
                           AuditService audit, CapstoneProperties props) {
        this.chatClient = chatClient;
        this.memory = memory;
        this.cases = cases;
        this.policy = policy;
        this.audit = audit;
        this.props = props;
    }

    public ChatResponse chat(String caseId, String question) {
        String context = cases.caseContextText(caseId);
        audit.append(caseId, "CHAT_QUESTION", "HUMAN", "questionHash " + DeterministicEvidenceSource.sha256(question).substring(0, 16));
        if (!"llm".equalsIgnoreCase(props.processorMode())) {
            return new ChatResponse(caseId, "Chat answers need LLM mode. Deterministic case summary:\n" + context, "RULES", false);
        }
        PolicyRetrieval pr = policy.search(question);
        try {
            String answer = chatClient.prompt()
                    .system(s -> s.text(systemPrompt).param("guardrails", SpringAiFraudCaseAgent.GUARDRAILS).param("caseContext", context)
                            .param("policyContext", SpringAiFraudCaseAgent.policyContext(pr)))
                    .user(question)
                    .advisors(MessageChatMemoryAdvisor.builder(memory).build())
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, caseId))
                    .call().content();
            return new ChatResponse(caseId, answer, "LLM", true);
        } catch (RuntimeException e) {
            log.warn("Chat model call failed for {}: {}", caseId, e.getClass().getSimpleName());
            return new ChatResponse(caseId, "The model is unavailable. Deterministic case summary:\n" + context, "LLM", false);
        }
    }
}
