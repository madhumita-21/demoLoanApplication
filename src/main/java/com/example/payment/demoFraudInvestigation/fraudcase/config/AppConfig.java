package com.example.payment.demoFraudInvestigation.fraudcase.config;

import com.example.payment.demoFraudInvestigation.fraudcase.agent.RulesFraudCaseAgent;
import com.example.payment.demoFraudInvestigation.fraudcase.agent.SpringAiFraudCaseAgent;
import com.example.payment.demoFraudInvestigation.fraudcase.application.*;
import com.example.payment.demoFraudInvestigation.fraudcase.knowledge.HashingEmbeddingModel;
import com.example.payment.demoFraudInvestigation.fraudcase.knowledge.PolicyKnowledgeService;
import com.example.payment.demoFraudInvestigation.fraudcase.persistence.*;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.*;
import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(CapstoneProperties.class)
public class AppConfig {
    private static final Logger log = LoggerFactory.getLogger(AppConfig.class);

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    EmbeddingModel embeddingModel(CapstoneProperties p) {
        return new HashingEmbeddingModel(p.retrieval().embeddingDimensions());
    }

    @Bean
    PolicyKnowledgeService policyKnowledgeService(EmbeddingModel model, CapstoneProperties p, Clock clock) {
        return new PolicyKnowledgeService(model, p.retrieval(), clock);
    }

    @Bean
    ApplicationRunner knowledgeLoader(PolicyKnowledgeService knowledge, CapstoneProperties p, AuditService audit) {
        return args -> {
            if (!p.knowledge().ingestOnStartup()) return;
            var results = knowledge.rebuild(p.knowledge().location());
            results.forEach(r -> audit.append("SYSTEM", "POLICY_INGESTED", "SYSTEM", r.document().documentId() + " v" + r.document().version()
                    + " chunks=" + r.document().chunks() + " quarantined=" + r.quarantinedChunkIds()));
            log.info("Ingested {} policy documents", results.size());
        };
    }

    @Bean
    AuditService auditService(AuditEventRepository repo, Clock clock) {
        return new AuditService(repo, clock);
    }

    @Bean
    TraceSink traceSink(ToolTraceRepository repo, AuditService audit, Clock clock) {
        return new JpaTraceSink(repo, audit, clock);
    }

    @Bean
    EvidenceSource evidenceSource(CapstoneProperties p) {
        return new DeterministicEvidenceSource(p.tools().deterministicSeed());
    }

    @Bean
    EvidenceToolkit evidenceToolkit(EvidenceSource source, PolicyKnowledgeService knowledge, TraceSink sink, AuditService audit,
                                    CapstoneProperties p, Clock clock) {
        return new EvidenceToolkit(source, knowledge, sink, audit, p, clock);
    }

    @Bean
    SpringAiEvidenceTools springAiEvidenceTools(EvidenceToolkit toolkit) {
        return new SpringAiEvidenceTools(toolkit);
    }

    @Bean
    ChatClient fraudChatClient(ChatClient.Builder builder) {
        return builder.build();
    }

    @Bean
    RulesFraudCaseAgent rulesFraudCaseAgent(EvidenceToolkit toolkit, CapstoneProperties p) {
        return new RulesFraudCaseAgent(toolkit, p);
    }

    @Bean
    SpringAiFraudCaseAgent springAiFraudCaseAgent(ChatClient client, SpringAiEvidenceTools tools, CapstoneProperties p) {
        return new SpringAiFraudCaseAgent(client, tools, p);
    }

    @Bean
    CaseMemoryService caseMemoryService(CapstoneProperties p, Clock clock) {
        return new CaseMemoryService(p.memory().windowSize(), p.memory().retention(), clock);
    }

    @Bean
    FraudCaseService fraudCaseService(FraudCaseRepository cases, TransactionClaimRepository claims, EvidenceItemRepository ev,
                                      RecommendationRepository recs, PolicyCitationRepository cites, RetrievedChunkRepository chunks,
                                      ToolTraceRepository traces, HumanReviewRepository reviews, AuditService audit, EvidenceToolkit toolkit,
                                      List<FraudCaseProcessor> processors, CapstoneProperties p, Clock clock) {
        return new FraudCaseService(cases, claims, ev, recs, cites, chunks, traces, reviews, audit, toolkit, processors, p, clock);
    }

    @Bean
    CaseChatService caseChatService(ChatClient client, CaseMemoryService memory, FraudCaseService cases, PolicyKnowledgeService knowledge,
                                    AuditService audit, CapstoneProperties p) {
        return new CaseChatService(client, memory, cases, knowledge, audit, p);
    }
}
