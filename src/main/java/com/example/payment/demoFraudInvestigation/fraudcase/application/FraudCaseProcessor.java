package com.example.payment.demoFraudInvestigation.fraudcase.application;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.FraudCaseContext;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.FraudCaseRecommendation;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.ProcessorMode;

public interface FraudCaseProcessor {
    ProcessorMode mode();

    FraudCaseRecommendation analyze(FraudCaseContext context);
}
