package com.example.payment.demoFraudInvestigation.fraudcase.domain;

import java.util.EnumSet;
import java.util.Set;

public enum CaseState {
    NEW, ENRICHING, INCOMPLETE, READY_FOR_REVIEW, UNDER_REVIEW, RESOLVED, CLOSED, ERROR;

    public Set<CaseState> allowedNext() {
        return switch (this) {
            case NEW -> EnumSet.of(ENRICHING, ERROR);
            case ENRICHING -> EnumSet.of(READY_FOR_REVIEW, INCOMPLETE, ERROR);
            case INCOMPLETE -> EnumSet.of(ENRICHING, CLOSED);
            case READY_FOR_REVIEW -> EnumSet.of(UNDER_REVIEW, ENRICHING);
            case UNDER_REVIEW -> EnumSet.of(RESOLVED, ENRICHING);
            case RESOLVED -> EnumSet.of(ENRICHING);
            case ERROR -> EnumSet.of(ENRICHING);
            case CLOSED -> EnumSet.noneOf(CaseState.class);
        };
    }

    public boolean canMoveTo(CaseState next) {
        return allowedNext().contains(next);
    }
}
