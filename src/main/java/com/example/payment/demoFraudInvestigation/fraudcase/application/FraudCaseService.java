package com.example.payment.demoFraudInvestigation.fraudcase.application;

import com.example.payment.demoFraudInvestigation.fraudcase.api.ApiModels.*;
import com.example.payment.demoFraudInvestigation.fraudcase.application.Exceptions.*;
import com.example.payment.demoFraudInvestigation.fraudcase.config.CapstoneProperties;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import com.example.payment.demoFraudInvestigation.fraudcase.knowledge.InjectionDetector;
import com.example.payment.demoFraudInvestigation.fraudcase.persistence.*;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.DeterministicEvidenceSource;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.EvidenceToolkit;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.PolicyEvidence;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.ToolResult;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates persistence, processor selection and audited state transitions. The model never owns state. */
public class FraudCaseService {
    private static final Logger log = LoggerFactory.getLogger(FraudCaseService.class);
    private static final Pattern PAN = Pattern.compile("(?<!\\d)(?:\\d[ -]?){13,19}(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    public static final List<String> BLOCKED_ACTIONS = List.of("BLOCK_CARD", "REFUND_OR_CREDIT", "TRANSFER_FUNDS", "FILE_REGULATORY_REPORT", "CONTACT_CUSTOMER");

    private final FraudCaseRepository cases;
    private final TransactionClaimRepository claims;
    private final EvidenceItemRepository evidenceRepo;
    private final RecommendationRepository recommendations;
    private final PolicyCitationRepository citations;
    private final RetrievedChunkRepository chunks;
    private final ToolTraceRepository traces;
    private final HumanReviewRepository reviews;
    private final AuditService audit;
    private final EvidenceToolkit toolkit;
    private final Map<ProcessorMode, FraudCaseProcessor> processors = new EnumMap<>(ProcessorMode.class);
    private final CapstoneProperties props;
    private final Clock clock;
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    public FraudCaseService(FraudCaseRepository cases, TransactionClaimRepository claims, EvidenceItemRepository evidenceRepo,
                            RecommendationRepository recommendations, PolicyCitationRepository citations, RetrievedChunkRepository chunks,
                            ToolTraceRepository traces, HumanReviewRepository reviews, AuditService audit, EvidenceToolkit toolkit,
                            List<FraudCaseProcessor> processorList, CapstoneProperties props, Clock clock) {
        this.cases = cases;
        this.claims = claims;
        this.evidenceRepo = evidenceRepo;
        this.recommendations = recommendations;
        this.citations = citations;
        this.chunks = chunks;
        this.traces = traces;
        this.reviews = reviews;
        this.audit = audit;
        this.toolkit = toolkit;
        processorList.forEach(p -> processors.put(p.mode(), p));
        this.props = props;
        this.clock = clock;
    }

    public ProcessorMode defaultMode() {
        return ProcessorMode.valueOf(props.processorMode().toUpperCase(Locale.ROOT));
    }

    // ---------- create / read ----------

    @Transactional
    public CaseView create(CreateCaseRequest req) {
        List<String> problems = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        req.transactions().forEach(t -> { if (!ids.add(t.transactionId())) problems.add("transactionId must be unique within a case: " + t.transactionId()); });
        List<String> texts = new ArrayList<>(List.of(req.statement()));
        if (req.claim().note() != null) texts.add(req.claim().note());
        if (req.attachmentsMetadata() != null) texts.addAll(req.attachmentsMetadata());
        for (String t : texts) {
            if (PAN.matcher(t).find()) problems.add("free text appears to contain a card number; use masked references only");
            if (EMAIL.matcher(t).find()) problems.add("free text appears to contain an email address; do not enter personal data");
        }
        if (!problems.isEmpty()) throw new ValidationFailedException(problems.stream().distinct().toList());

        Instant now = clock.instant();
        FraudCaseEntity c = new FraudCaseEntity();
        c.caseId = newCaseId();
        c.state = CaseState.NEW;
        c.channel = req.channel();
        c.customerRef = req.customerRef();
        c.accountAgeBand = req.accountAgeBand();
        c.customerPresent = req.customerPresent();
        c.reportedAt = req.reportedAt() == null ? now : req.reportedAt();
        c.statement = req.statement();
        ClaimInput cl = req.claim();
        c.recognisesMerchant = cl.recognisesMerchant();
        c.cardPossession = cl.cardPossession();
        c.claimedIssue = cl.claimedIssue();
        c.contactOutcome = cl.contactOutcome();
        c.claimNote = cl.note();
        c.consentToInvestigate = cl.consentToInvestigate();
        c.attachmentsMetadata = req.attachmentsMetadata() == null ? new ArrayList<>() : new ArrayList<>(req.attachmentsMetadata());
        c.createdAt = now;
        c.updatedAt = now;
        cases.save(c);
        for (TransactionInput t : req.transactions()) {
            TransactionClaimEntity e = new TransactionClaimEntity();
            e.caseId = c.caseId;
            e.transactionRef = t.transactionId();
            e.txnTimestamp = t.timestamp();
            e.amount = t.amount();
            e.currency = t.currency();
            e.merchant = t.merchant();
            e.channel = t.channel();
            e.status = t.status();
            e.issueType = cl.claimedIssue();
            e.statement = req.statement();
            claims.save(e);
        }
        audit.append(c.caseId, "CASE_CREATED", "HUMAN", "case created with " + req.transactions().size() + " transaction(s), channel " + req.channel());
        if (texts.stream().anyMatch(InjectionDetector::suspicious)) {
            audit.append(c.caseId, "INPUT_FLAGGED", "SYSTEM", "instruction-like text found in customer free text; treated strictly as data");
        }
        return view(c.caseId);
    }

    private String newCaseId() {
        int year = clock.instant().atZone(ZoneOffset.UTC).getYear();
        String id;
        do {
            id = String.format("CASE-%d-%06d", year, 100000 + new Random().nextInt(900000));
        } while (cases.existsById(id));
        return id;
    }

    private FraudCaseEntity find(String caseId) {
        return cases.findById(caseId).orElseThrow(() -> new CaseNotFoundException(caseId));
    }

    public CaseView get(String caseId) {
        find(caseId);
        return view(caseId);
    }

    // ---------- analysis ----------

    public CaseView analyze(String caseId, ProcessorMode requested) {
        FraudCaseEntity c = find(caseId);
        ProcessorMode mode = requested == null ? defaultMode() : requested;
        if (c.state == CaseState.RESOLVED || c.state == CaseState.CLOSED) throw new InvalidStateException("Case is " + c.state + "; reopen it through an audited action first");
        if (c.state == CaseState.READY_FOR_REVIEW || c.state == CaseState.UNDER_REVIEW) {
            Optional<RecommendationEntity> latest = recommendations.findFirstByCaseIdOrderByRecommendationIdDesc(caseId);
            if (latest.isPresent() && latest.get().mode == mode) return view(caseId);
        }
        if (!inFlight.add(caseId)) throw new InvalidStateException("Analysis already in progress for this case");
        try {
            if (c.state != CaseState.ENRICHING) transition(c, CaseState.ENRICHING, "SYSTEM", "analysis started in " + mode + " mode");
            ToolRun run = null;
            try {
                List<TransactionInput> txns = claims.findByCaseIdOrderByClaimIdAsc(caseId).stream()
                        .map(e -> new TransactionInput(e.transactionRef, e.txnTimestamp, e.amount, e.currency, e.merchant, e.channel, e.status)).toList();
                ClaimInput claim = new ClaimInput(c.recognisesMerchant, c.cardPossession, c.claimedIssue, c.contactOutcome, c.claimNote, c.consentToInvestigate);
                run = new ToolRun(caseId, c.customerRef, c.accountAgeBand, c.reportedAt, txns);
                addClaimEvidence(run, claim);
                List<String> plan = InvestigationPlanner.plan(claim, txns);
                audit.append(caseId, "PLAN_CREATED", "SYSTEM", String.join(" | ", plan));
                String query = InvestigationPlanner.policyQuery(claim);
                ToolResult<PolicyEvidence> pr = toolkit.retrievePolicyEvidence(run, query);
                PolicyRetrieval policy = new PolicyRetrieval(query, props.retrieval().similarityThreshold(), props.retrieval().topK(),
                        pr.ok() ? pr.data().chunks() : List.of());
                if (!pr.ok()) run.addMissing("policy retrieval");
                FraudCaseContext ctx = new FraudCaseContext(caseId, c.customerRef, c.accountAgeBand, c.channel, c.reportedAt, c.statement, txns, claim, plan, policy, run);
                FraudCaseRecommendation rec = processors.get(mode).analyze(ctx);
                RecommendationValidator.requireValid(rec, ctx);
                persist(c, rec, ctx, mode);
                transition(c, run.transactionLookupFailed() ? CaseState.INCOMPLETE : CaseState.READY_FOR_REVIEW, "SYSTEM",
                        "recommendation " + rec.classification() + " saved");
                return view(caseId);
            } catch (RuntimeException e) {
                log.error("Analysis failed for {}: {}", caseId, e.getClass().getSimpleName());
                FraudCaseEntity fresh = find(caseId);
                if (fresh.state == CaseState.ENRICHING) transition(fresh, CaseState.ERROR, "SYSTEM", "processing error " + e.getClass().getSimpleName());
                throw new ProcessingException("Analysis failed; the case is in ERROR state and can be retried");
            }
        } finally {
            inFlight.remove(caseId);
        }
    }

    private void addClaimEvidence(ToolRun run, ClaimInput c) {
        Instant now = clock.instant();
        run.evidence().add(new EvidenceSignal("CLAIM_MERCHANT", c.recognisesMerchant() ? "customer recognises merchant" : "customer denies recognising merchant", Severity.LOW, "customer-statement", now));
        run.evidence().add(new EvidenceSignal("CLAIM_ISSUE", "claimed issue " + c.claimedIssue() + "; card possession " + c.cardPossession(), Severity.LOW, "customer-statement", now));
    }

    @Transactional
    protected void persist(FraudCaseEntity c, FraudCaseRecommendation rec, FraudCaseContext ctx, ProcessorMode mode) {
        ToolRun run = ctx.toolRun();
        RecommendationEntity r = new RecommendationEntity();
        r.caseId = c.caseId;
        r.mode = mode;
        r.classification = rec.classification();
        r.route = rec.recommendedRoute();
        r.risk = rec.riskLevel();
        r.confidence = rec.confidence();
        r.humanReviewRequired = rec.humanReviewRequired();
        r.rationale = rec.rationale();
        r.fallbackReason = rec.fallbackReason();
        r.schemaStatus = rec.fallbackReason() == null ? "VALID" : "VALID_FALLBACK";
        r.runConfig = "mode=" + mode + ";model=" + (mode == ProcessorMode.LLM ? props.llm().modelLabel() : "none") + ";promptVersion=" + props.llm().promptVersion()
                + ";seed=" + props.tools().deterministicSeed() + ";topK=" + props.retrieval().topK() + ";threshold=" + props.retrieval().similarityThreshold()
                + ";embedding=" + props.retrieval().embeddingModel() + ";rulesPriority=" + props.rules().priority();
        r.plan = ctx.plan();
        r.evidenceSummary = rec.evidenceSummary();
        r.missingInformation = rec.missingInformation();
        r.contradictions = rec.contradictions();
        r.rulesFired = rec.rulesFired();
        r.inputFacts = rec.inputFacts();
        r.toolTraceIds = rec.toolTraceIds();
        r.createdAt = clock.instant();
        recommendations.save(r);
        for (PolicyCitation pc : rec.policyCitations()) {
            PolicyCitationEntity e = new PolicyCitationEntity();
            e.recommendationId = r.recommendationId;
            e.source = pc.source();
            e.section = pc.section();
            e.chunkId = pc.chunkId();
            e.score = pc.score();
            citations.save(e);
        }
        for (PolicyChunk pc : run.retrievedChunks()) {
            RetrievedChunkEntity e = new RetrievedChunkEntity();
            e.caseId = c.caseId;
            e.recommendationId = r.recommendationId;
            e.chunkId = pc.chunkId();
            e.source = pc.source();
            e.documentId = pc.documentId();
            e.version = pc.version();
            e.section = pc.section();
            e.score = pc.score();
            e.text = pc.text();
            chunks.save(e);
        }
        for (EvidenceSignal s : run.evidence()) {
            EvidenceItemEntity e = new EvidenceItemEntity();
            e.caseId = c.caseId;
            e.recommendationId = r.recommendationId;
            e.type = s.type();
            e.value = s.value();
            e.severity = s.severity();
            e.source = s.source();
            e.observedAt = s.observedAt();
            evidenceRepo.save(e);
        }
        audit.append(c.caseId, "RECOMMENDATION_CREATED", mode == ProcessorMode.LLM ? "AGENT" : "SYSTEM",
                "recommendation " + r.recommendationId + " " + rec.classification() + " " + rec.recommendedRoute() + " mode " + mode
                        + " rules=" + rec.rulesFired() + " tools=" + rec.toolTraceIds() + " citations=" + rec.policyCitations().stream().map(PolicyCitation::chunkId).toList()
                        + (rec.fallbackReason() != null ? " fallback" : ""));
    }

    // ---------- state transitions ----------

    private void transition(FraudCaseEntity c, CaseState next, String actor, String reason) {
        CaseState from = c.state;
        if (!from.canMoveTo(next)) throw new InvalidStateException("Transition " + from + " -> " + next + " is not allowed");
        c.state = next;
        c.updatedAt = clock.instant();
        try {
            c.version = cases.save(c).version;
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new InvalidStateException("Case was modified concurrently; retry");
        }
        audit.append(c.caseId, "STATE_CHANGED", actor, from + " -> " + next + ": " + reason);
    }

    // ---------- human review ----------

    public CaseView startReview(String caseId, String reviewer) {
        FraudCaseEntity c = find(caseId);
        transition(c, CaseState.UNDER_REVIEW, "HUMAN", "review started by " + reviewer);
        return view(caseId);
    }

    public CaseView review(String caseId, ReviewRequest req) {
        FraudCaseEntity c = find(caseId);
        if (c.state != CaseState.READY_FOR_REVIEW && c.state != CaseState.UNDER_REVIEW) {
            throw new InvalidStateException("Case must be READY_FOR_REVIEW or UNDER_REVIEW to record a disposition (is " + c.state + ")");
        }
        RecommendationEntity rec = recommendations.findFirstByCaseIdOrderByRecommendationIdDesc(caseId)
                .orElseThrow(() -> new InvalidStateException("No recommendation to review"));
        Route finalRoute = switch (req.disposition()) {
            case ACCEPTED -> rec.route;
            case MODIFIED -> {
                if (req.finalRoute() == null) throw new ValidationFailedException(List.of("finalRoute is required when disposition is MODIFIED"));
                yield req.finalRoute();
            }
            default -> req.finalRoute();
        };
        if (c.state == CaseState.READY_FOR_REVIEW) transition(c, CaseState.UNDER_REVIEW, "HUMAN", "review started by " + req.reviewer());
        HumanReviewEntity h = new HumanReviewEntity();
        h.caseId = caseId;
        h.recommendationId = rec.recommendationId;
        h.disposition = req.disposition();
        h.finalRoute = finalRoute;
        h.reason = req.reason();
        h.reviewer = req.reviewer();
        h.reviewedAt = clock.instant();
        reviews.save(h);
        audit.append(caseId, "REVIEW_RECORDED", "HUMAN", "review " + h.reviewId + " disposition " + req.disposition() + " finalRoute " + finalRoute
                + " (recommended " + rec.route + ") by " + req.reviewer() + " reasonHash " + DeterministicEvidenceSource.sha256(req.reason()).substring(0, 12));
        transition(c, req.disposition() == Disposition.MORE_INFO_REQUESTED ? CaseState.ENRICHING : CaseState.RESOLVED, "HUMAN", "disposition " + req.disposition());
        return view(caseId);
    }

    public CaseView reopen(String caseId, ReasonRequest req) {
        FraudCaseEntity c = find(caseId);
        if (c.state != CaseState.RESOLVED) throw new InvalidStateException("Only RESOLVED cases can be reopened");
        audit.append(caseId, "CASE_REOPENED", "HUMAN", "reopened by " + req.actor() + " reasonHash " + DeterministicEvidenceSource.sha256(req.reason()).substring(0, 12));
        transition(c, CaseState.ENRICHING, "HUMAN", "reopened");
        return view(caseId);
    }

    public CaseView close(String caseId, ReasonRequest req) {
        FraudCaseEntity c = find(caseId);
        transition(c, CaseState.CLOSED, "HUMAN", "closed by " + req.actor());
        return view(caseId);
    }

    // ---------- views ----------

    public String caseContextText(String caseId) {
        CaseView v = view(caseId);
        StringBuilder sb = new StringBuilder();
        CaseSummary s = v.summary();
        sb.append("caseId: ").append(s.caseId()).append("\nstate: ").append(s.state()).append("\ncustomerRef (masked): ").append(s.customerRef())
                .append("\nclaim: ").append(s.claim().claimedIssue()).append(", recognisesMerchant=").append(s.claim().recognisesMerchant())
                .append(", cardPossession=").append(s.claim().cardPossession()).append('\n');
        v.transactions().forEach(t -> sb.append("transaction: ").append(t.transactionId()).append(' ').append(t.amount()).append(' ').append(t.currency()).append(' ').append(t.status()).append(" merchant ").append(t.merchant()).append('\n'));
        sb.append("<<<UNTRUSTED_CUSTOMER_STATEMENT\n").append(s.statement()).append("\nUNTRUSTED_CUSTOMER_STATEMENT>>>\n");
        if (v.recommendation() != null) {
            FraudCaseRecommendation r = v.recommendation().recommendation();
            sb.append("latest recommendation (advisory, mode ").append(r.mode()).append("): ").append(r.classification()).append(" / ").append(r.recommendedRoute())
                    .append(" / risk ").append(r.riskLevel()).append(" / confidence ").append(r.confidence()).append("\nevidence: ").append(r.evidenceSummary())
                    .append("\nmissing: ").append(r.missingInformation()).append("\ncontradictions: ").append(r.contradictions())
                    .append("\ncitations: ").append(r.policyCitations().stream().map(PolicyCitation::chunkId).toList()).append("\nrationale: ").append(r.rationale()).append('\n');
        } else sb.append("No recommendation has been generated yet.\n");
        return sb.toString();
    }

    public CaseView view(String caseId) {
        FraudCaseEntity c = find(caseId);
        ClaimInput claim = new ClaimInput(c.recognisesMerchant, c.cardPossession, c.claimedIssue, c.contactOutcome, c.claimNote, c.consentToInvestigate);
        CaseSummary summary = new CaseSummary(c.caseId, c.state, c.channel, c.customerRef, c.accountAgeBand, c.customerPresent, c.reportedAt,
                c.statement, claim, c.attachmentsMetadata, c.createdAt, c.updatedAt);
        List<TransactionView> txns = claims.findByCaseIdOrderByClaimIdAsc(caseId).stream()
                .map(t -> new TransactionView(t.transactionRef, t.txnTimestamp, t.amount, t.currency, t.merchant, t.channel, t.status)).toList();
        List<RecommendationEntity> history = recommendations.findByCaseIdOrderByRecommendationIdAsc(caseId);
        RecommendationView latest = history.isEmpty() ? null : toView(history.get(history.size() - 1));
        Long latestId = history.isEmpty() ? null : history.get(history.size() - 1).recommendationId;
        List<EvidenceView> evidence = evidenceRepo.findByCaseIdOrderByEvidenceIdAsc(caseId).stream()
                .filter(e -> Objects.equals(e.recommendationId, latestId))
                .map(e -> new EvidenceView(e.evidenceId, e.recommendationId, e.type, e.value, e.severity, e.source, e.observedAt)).toList();
        List<ToolTraceView> trace = traces.findByCaseIdOrderByTraceIdAsc(caseId).stream()
                .map(t -> new ToolTraceView("tool-" + t.traceId, t.toolName, t.requestHash, t.status, t.durationMs, t.resultSummary, t.createdAt)).toList();
        List<ReviewView> revs = reviews.findByCaseIdOrderByReviewIdAsc(caseId).stream()
                .map(h -> new ReviewView(h.reviewId, h.recommendationId, h.disposition, h.finalRoute, h.reason, h.reviewer, h.reviewedAt)).toList();
        List<AuditEventView> events = audit.events(caseId).stream()
                .map(a -> new AuditEventView("evt-" + a.eventId, a.eventType, a.actorType, a.timestamp, a.payloadHash, a.detail)).toList();
        return new CaseView(summary, txns, evidence, latest, history.stream().map(h -> h.recommendationId).toList(), trace, revs, events, BLOCKED_ACTIONS);
    }

    private RecommendationView toView(RecommendationEntity r) {
        List<PolicyCitation> cites = citations.findByRecommendationId(r.recommendationId).stream()
                .map(p -> new PolicyCitation(p.source, p.section, p.chunkId, p.score)).toList();
        FraudCaseRecommendation rec = new FraudCaseRecommendation(r.caseId, r.mode, r.classification, r.risk, r.route, r.confidence, r.humanReviewRequired,
                r.evidenceSummary, cites, r.missingInformation, r.contradictions, r.rulesFired, r.inputFacts, r.toolTraceIds, r.rationale, r.fallbackReason);
        List<ChunkView> cv = chunks.findByRecommendationId(r.recommendationId).stream()
                .map(k -> new ChunkView(k.chunkId, k.source, k.documentId, k.version, k.section, k.score, k.text)).toList();
        return new RecommendationView(r.recommendationId, r.createdAt, rec, r.plan, r.schemaStatus, r.runConfig, cv);
    }
}
