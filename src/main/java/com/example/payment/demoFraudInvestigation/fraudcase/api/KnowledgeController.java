package com.example.payment.demoFraudInvestigation.fraudcase.api;

import com.example.payment.demoFraudInvestigation.fraudcase.api.ApiModels.IngestRequest;
import com.example.payment.demoFraudInvestigation.fraudcase.application.AuditService;
import com.example.payment.demoFraudInvestigation.fraudcase.config.CapstoneProperties;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.PolicyRetrieval;
import com.example.payment.demoFraudInvestigation.fraudcase.knowledge.PolicyKnowledgeService;
import com.example.payment.demoFraudInvestigation.fraudcase.knowledge.PolicyKnowledgeService.DocumentInfo;
import com.example.payment.demoFraudInvestigation.fraudcase.knowledge.PolicyKnowledgeService.IngestResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {
    private final PolicyKnowledgeService knowledge;
    private final AuditService audit;
    private final CapstoneProperties props;

    public KnowledgeController(PolicyKnowledgeService knowledge, AuditService audit, CapstoneProperties props) {
        this.knowledge = knowledge;
        this.audit = audit;
        this.props = props;
    }

    /** No body: rebuild the index from the classpath knowledge pack. With documents: ingest (or replace) those documents. */
    @PostMapping("/ingest")
    public Map<String, Object> ingest(@RequestBody(required = false) IngestRequest request) {
        List<IngestResult> results = new ArrayList<>();
        if (request == null || request.documents() == null || request.documents().isEmpty() || Boolean.TRUE.equals(request.rebuild())) {
            results.addAll(knowledge.rebuild(props.knowledge().location()));
        }
        if (request != null && request.documents() != null) {
            request.documents().forEach(d -> results.add(knowledge.ingest(d.source(), d.content())));
        }
        results.forEach(r -> audit.append("SYSTEM", "POLICY_INGESTED", "HUMAN", r.document().documentId() + " v" + r.document().version()
                + " replaced=" + r.replacedVersion() + " chunks=" + r.document().chunks() + " quarantined=" + r.quarantinedChunkIds()));
        return Map.of("ingested", results, "embeddingModel", props.retrieval().embeddingModel(), "dimensions", props.retrieval().embeddingDimensions());
    }

    @GetMapping("/search")
    public PolicyRetrieval search(@RequestParam("q") String q) {
        return knowledge.search(q);
    }

    @GetMapping("/documents")
    public List<DocumentInfo> documents() {
        return knowledge.documents();
    }
}
