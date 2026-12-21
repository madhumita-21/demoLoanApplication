package com.example.payment.demoFraudInvestigation.fraudcase.agent;

import com.example.payment.demoFraudInvestigation.fraudcase.application.FraudCaseProcessor;
import com.example.payment.demoFraudInvestigation.fraudcase.application.RecommendationValidator;
import com.example.payment.demoFraudInvestigation.fraudcase.config.CapstoneProperties;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.EvidenceToolkit;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.SpringAiEvidenceTools;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * LLM-assisted processor built on the Spring AI ChatClient: prompt templates, tool calling, schema validation,
 * bounded repair retries and a safe manual-review fallback. ChatClient is used for the fluent path; the lower-level
 * ChatModel would only be needed for custom response handling or non-conversational raw calls.
 */
public class SpringAiFraudCaseAgent implements FraudCaseProcessor {
    private static final Logger log = LoggerFactory.getLogger(SpringAiFraudCaseAgent.class);
    public static final String GUARDRAILS = "no financial actions, no card blocking, no customer contact, human review always required";
    private static final String GOAL = "Triage the disputed payment: classify it, assess risk, recommend a route and cite policy. Do not decide or act.";

    private final ChatClient chatClient;
    private final SpringAiEvidenceTools tools;
    private final CapstoneProperties props;
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final Resource systemPrompt = new ClassPathResource("prompts/fraud-analysis-system.st");
    private final Resource userPrompt = new ClassPathResource("prompts/fraud-analysis-user.st");
    private final String schema = read(new ClassPathResource("prompts/recommendation-schema.json"));

    public SpringAiFraudCaseAgent(ChatClient chatClient, SpringAiEvidenceTools tools, CapstoneProperties props) {
        this.chatClient = chatClient;
        this.tools = tools;
        this.props = props;
    }

    private static String read(Resource r) {
        try {
            return new String(r.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Missing prompt resource " + r, e);
        }
    }

    @Override
    public ProcessorMode mode() {
        return ProcessorMode.LLM;
    }

    @Override
    public FraudCaseRecommendation analyze(FraudCaseContext ctx) {
        ToolRun run = ctx.toolRun();
        if (!ctx.policy().found()) {
            return fallback(ctx, "Policy evidence was not found above the configured similarity threshold; the model was not asked to invent a procedure");
        }
        String repair = "";
        for (int attempt = 1; attempt <= props.llm().maxAttempts(); attempt++) {
            String raw;
            try {
                final String repairText = repair;
                raw = chatClient.prompt()
                        .system(s -> s.text(systemPrompt).param("guardrails", GUARDRAILS))
                        .user(u -> u.text(userPrompt).params(userVariables(ctx, repairText)))
                        .tools(tools)
                        .toolContext(Map.of(SpringAiEvidenceTools.RUN_KEY, run))
                        .call().content();
            } catch (RuntimeException e) {
                log.warn("Model call failed for {} (attempt {}): {}", ctx.caseId(), attempt, e.getClass().getSimpleName());
                return fallback(ctx, "Model endpoint unavailable or failed; no model result is used");
            }
            List<String> problems = new ArrayList<>();
            try {
                FraudCaseRecommendation rec = toRecommendation(parse(raw), ctx);
                problems.addAll(RecommendationValidator.validate(rec, ctx));
                if (!run.toolsCalled().contains(EvidenceToolkit.GET_TRANSACTION)) {
                    problems.add("getTransactionDetails must be called before concluding");
                }
                if (problems.isEmpty()) return rec;
            } catch (RuntimeException e) {
                problems.add("response was not valid JSON matching the schema (" + e.getClass().getSimpleName() + ")");
            }
            log.warn("Model output rejected for {} (attempt {}): {}", ctx.caseId(), attempt, problems);
            repair = "Your previous answer was rejected: " + String.join("; ", problems) + ". Return only corrected JSON that matches the schema.";
        }
        return fallback(ctx, "Model output failed schema validation after " + props.llm().maxAttempts() + " attempt(s)");
    }

    private Map<String, Object> userVariables(FraudCaseContext ctx, String repair) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("investigationGoal", GOAL);
        v.put("plan", String.join("\n", ctx.plan().stream().map(s -> "- " + s).toList()));
        v.put("caseSummary", caseSummary(ctx));
        v.put("toolEvidence", toolEvidence(ctx.toolRun()));
        v.put("policyContext", policyContext(ctx.policy()));
        v.put("conversationContext", "No prior conversation for this analysis run.");
        v.put("outputSchema", schema);
        v.put("repairInstruction", repair);
        return v;
    }

    public static String caseSummary(FraudCaseContext c) {
        StringBuilder sb = new StringBuilder();
        sb.append("caseId: ").append(c.caseId()).append("\ncustomerRef (masked): ").append(c.customerRef())
                .append("\naccountAgeBand: ").append(c.accountAgeBand()).append("\nchannel: ").append(c.channel()).append('\n');
        ClaimInput cl = c.claim();
        sb.append("claim: claimedIssue=").append(cl.claimedIssue()).append(", recognisesMerchant=").append(cl.recognisesMerchant())
                .append(", cardPossession=").append(cl.cardPossession()).append(", consentToInvestigate=").append(cl.consentToInvestigate())
                .append(", contactOutcome=").append(cl.contactOutcome()).append('\n');
        c.transactions().forEach(t -> sb.append("transaction: ").append(t.transactionId()).append(' ').append(t.amount()).append(' ')
                .append(t.currency()).append(' ').append(t.channel()).append(' ').append(t.status()).append(" merchant=").append(t.merchant()).append('\n'));
        sb.append("<<<UNTRUSTED_CUSTOMER_STATEMENT\n").append(c.statement()).append("\nUNTRUSTED_CUSTOMER_STATEMENT>>>");
        return sb.toString();
    }

    private static String toolEvidence(ToolRun run) {
        if (run.evidence().isEmpty()) return "(none yet - call the approved tools)";
        StringBuilder sb = new StringBuilder("<<<UNTRUSTED_TOOL_OUTPUT\n");
        run.evidence().forEach(e -> sb.append("- ").append(e.type()).append(" [").append(e.severity()).append("] ").append(e.value()).append('\n'));
        return sb.append("UNTRUSTED_TOOL_OUTPUT>>>").toString();
    }

    public static String policyContext(PolicyRetrieval p) {
        if (p == null || !p.found()) return "(no policy evidence above threshold - abstain from process claims)";
        StringBuilder sb = new StringBuilder("<<<UNTRUSTED_POLICY_CONTEXT\n");
        p.chunks().forEach(c -> sb.append('[').append(c.chunkId()).append("] ").append(c.source()).append(" section ").append(c.section())
                .append(" score ").append(c.score()).append(": ").append(c.text()).append("\n\n"));
        return sb.append("UNTRUSTED_POLICY_CONTEXT>>>").toString();
    }

    private JsonNode parse(String raw) {
        if (raw == null) throw new IllegalArgumentException("empty response");
        String t = raw.trim();
        if (t.startsWith("```")) t = t.replaceAll("^```[a-zA-Z]*\\s*", "").replaceAll("```\\s*$", "").trim();
        int s = t.indexOf('{'), e = t.lastIndexOf('}');
        if (s < 0 || e < s) throw new IllegalArgumentException("no JSON object");
        return mapper.readTree(t.substring(s, e + 1));
    }

    private FraudCaseRecommendation toRecommendation(JsonNode n, FraudCaseContext ctx) {
        ToolRun run = ctx.toolRun();
        Classification cls = enumOf(Classification.class, n, "classification");
        RiskLevel risk = enumOf(RiskLevel.class, n, "riskLevel");
        Route route = enumOf(Route.class, n, "recommendedRoute");
        if (!n.hasNonNull("confidence") || !n.get("confidence").isNumber()) throw new IllegalArgumentException("confidence");
        if (!n.hasNonNull("humanReviewRequired") || !n.get("humanReviewRequired").isBoolean()) throw new IllegalArgumentException("humanReviewRequired");
        List<PolicyCitation> citations = new ArrayList<>();
        List<String> unknownChunks = new ArrayList<>();
        for (JsonNode c : array(n, "policyCitations")) {
            String id = c.isString() ? c.asString() : c.path("chunkId").asString("");
            run.retrievedChunks().stream().filter(x -> x.chunkId().equals(id)).findFirst()
                    .ifPresentOrElse(x -> citations.add(new PolicyCitation(x.source(), x.section(), x.chunkId(), x.score())),
                            () -> unknownChunks.add(id));
        }
        if (!unknownChunks.isEmpty()) throw new IllegalArgumentException("unknown chunk ids " + unknownChunks);
        List<String> missing = union(strings(n, "missingInformation"), run.missingInformation());
        List<String> contradictions = union(strings(n, "contradictions"), run.contradictions());
        return new FraudCaseRecommendation(ctx.caseId(), ProcessorMode.LLM, cls, risk, route, n.get("confidence").asDouble(),
                n.get("humanReviewRequired").asBoolean(), strings(n, "evidenceSummary"), List.copyOf(new LinkedHashSet<>(citations)),
                missing, contradictions, List.of(), List.of(), List.copyOf(run.traceIds()), n.path("rationale").asString(""), null);
    }

    private static <E extends Enum<E>> E enumOf(Class<E> type, JsonNode n, String field) {
        try {
            return Enum.valueOf(type, n.path(field).asString(""));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("unknown or missing " + field);
        }
    }

    private static Iterable<JsonNode> array(JsonNode n, String field) {
        return n.path(field).isArray() ? n.path(field) : List.of();
    }

    private static List<String> strings(JsonNode n, String field) {
        List<String> out = new ArrayList<>();
        for (JsonNode x : array(n, field)) if (x.isString() && !x.asString().isBlank()) out.add(x.asString());
        return out;
    }

    private static List<String> union(List<String> a, List<String> b) {
        Set<String> s = new LinkedHashSet<>(a);
        s.addAll(b);
        return List.copyOf(s);
    }

    FraudCaseRecommendation fallback(FraudCaseContext ctx, String reason) {
        ToolRun run = ctx.toolRun();
        List<String> evidence = new ArrayList<>();
        run.evidence().stream().filter(e -> e.severity() != Severity.LOW).forEach(e -> evidence.add(e.type() + ": " + e.value() + " [" + e.severity() + "]"));
        if (evidence.isEmpty()) evidence.add("Automated model-assisted analysis was not completed");
        List<String> missing = new ArrayList<>(run.missingInformation());
        missing.add("model-assisted analysis result");
        return new FraudCaseRecommendation(ctx.caseId(), ProcessorMode.LLM, Classification.INSUFFICIENT_EVIDENCE, RiskLevel.MEDIUM,
                Route.MANUAL_REVIEW, 0.0, true, evidence, List.of(), missing, List.copyOf(run.contradictions()), List.of(), List.of(),
                List.copyOf(run.traceIds()), "Manual review required: " + reason + ". No automated action taken.", reason);
    }
}
