package com.example.payment.demoFraudInvestigation.fraudcase.api;

import com.example.payment.demoFraudInvestigation.fraudcase.api.ApiModels.*;
import com.example.payment.demoFraudInvestigation.fraudcase.application.CaseChatService;
import com.example.payment.demoFraudInvestigation.fraudcase.application.FraudCaseService;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.CreateCaseRequest;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.ProcessorMode;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cases")
public class FraudCaseController {
    private final FraudCaseService service;
    private final CaseChatService chat;

    public FraudCaseController(FraudCaseService service, CaseChatService chat) {
        this.service = service;
        this.chat = chat;
    }

    @PostMapping
    public ResponseEntity<CaseView> create(@Valid @RequestBody CreateCaseRequest request) {
        CaseView v = service.create(request);
        return ResponseEntity.created(URI.create("/api/cases/" + v.summary().caseId())).body(v);
    }

    @PostMapping("/{caseId}/analyze")
    public CaseView analyze(@PathVariable String caseId, @RequestParam(required = false) ProcessorMode mode) {
        return service.analyze(caseId, mode);
    }

    @GetMapping("/{caseId}")
    public CaseView get(@PathVariable String caseId) {
        return service.get(caseId);
    }

    @PostMapping("/{caseId}/chat")
    public ChatResponse chat(@PathVariable String caseId, @Valid @RequestBody ChatRequest request) {
        return chat.chat(caseId, request.question());
    }

    @PostMapping("/{caseId}/review")
    public CaseView review(@PathVariable String caseId, @Valid @RequestBody ReviewRequest request) {
        return service.review(caseId, request);
    }

    @PostMapping("/{caseId}/reopen")
    public CaseView reopen(@PathVariable String caseId, @Valid @RequestBody ReasonRequest request) {
        return service.reopen(caseId, request);
    }

    @PostMapping("/{caseId}/close")
    public CaseView close(@PathVariable String caseId, @Valid @RequestBody ReasonRequest request) {
        return service.close(caseId, request);
    }
}
