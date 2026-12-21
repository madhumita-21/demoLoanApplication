package com.example.payment.demoFraudInvestigation.fraudcase.domain;

public enum Route {
    FRAUD_INVESTIGATION(Classification.UNAUTHORISED_TRANSACTION),
    MERCHANT_DISPUTE(Classification.MERCHANT_OR_BILLING_DISPUTE),
    PAYMENT_OPERATIONS(Classification.DUPLICATE_OR_PROCESSING_ERROR),
    SERVICE_RESOLUTION(Classification.CUSTOMER_QUERY),
    MANUAL_REVIEW(Classification.INSUFFICIENT_EVIDENCE);

    private final Classification classification;

    Route(Classification classification) {
        this.classification = classification;
    }

    public Classification classification() {
        return classification;
    }

    public static Route forClassification(Classification c) {
        for (Route r : values()) {
            if (r.classification == c) return r;
        }
        throw new IllegalArgumentException("No route for " + c);
    }
}
