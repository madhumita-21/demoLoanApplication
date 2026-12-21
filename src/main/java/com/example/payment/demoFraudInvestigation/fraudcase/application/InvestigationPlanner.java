package com.example.payment.demoFraudInvestigation.fraudcase.application;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.EvidenceToolkit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Deterministic initial intent classification and investigation plan. */
public final class InvestigationPlanner {
    private InvestigationPlanner() {}

    public static Set<String> toolsFor(ClaimInput claim) {
        Set<String> tools = new LinkedHashSet<>();
        tools.add(EvidenceToolkit.GET_TRANSACTION);
        if (claim.claimedIssue() != ClaimedIssue.QUERY) {
            tools.add(EvidenceToolkit.GET_CUSTOMER);
            tools.add(EvidenceToolkit.CHECK_DEVICE_GEO);
            tools.add(EvidenceToolkit.GET_MERCHANT);
            tools.add(EvidenceToolkit.GET_PRIOR);
        }
        tools.add(EvidenceToolkit.RETRIEVE_POLICY);
        tools.add(EvidenceToolkit.CALC_SLA);
        return tools;
    }

    public static String initialIntent(ClaimInput claim) {
        return switch (claim.claimedIssue()) {
            case UNAUTHORISED -> "Possible unauthorised card-not-present use";
            case NON_DELIVERY, CANCELLED_SERVICE, AMOUNT_DISPUTE -> "Possible merchant or billing dispute";
            case DUPLICATE_CHARGE -> "Possible duplicate or processing error";
            case QUERY -> "Customer query about a transaction";
        };
    }

    public static String policyQuery(ClaimInput claim) {
        return switch (claim.claimedIssue()) {
            case UNAUTHORISED -> "unrecognised card-not-present transaction device geo authentication evidence fraud escalation";
            case NON_DELIVERY, CANCELLED_SERVICE, AMOUNT_DISPUTE -> "recognised merchant goods services not delivered cancelled billing amount dispute";
            case DUPLICATE_CHARGE -> "duplicate transaction same merchant amount processing error payment operations";
            case QUERY -> "customer query explanation transaction details service resolution queue";
        };
    }

    public static String classificationQuery(Classification c) {
        return switch (c) {
            case UNAUTHORISED_TRANSACTION -> "unrecognised card-not-present transaction device geo authentication evidence fraud escalation";
            case MERCHANT_OR_BILLING_DISPUTE -> "recognised merchant goods services not delivered cancelled billing amount dispute";
            case DUPLICATE_OR_PROCESSING_ERROR -> "duplicate transaction same merchant amount processing error payment operations";
            case CUSTOMER_QUERY -> "customer query explanation transaction details service resolution queue";
            case INSUFFICIENT_EVIDENCE -> "insufficient evidence manual review evidence request";
        };
    }

    public static List<String> plan(ClaimInput claim, List<TransactionInput> txns) {
        List<String> steps = new ArrayList<>();
        steps.add("Classify initial intent: " + initialIntent(claim));
        steps.add("Look up " + txns.size() + " transaction(s) with getTransactionDetails");
        if (claim.claimedIssue() != ClaimedIssue.QUERY) {
            steps.add("Gather customer, device/geo, merchant and prior-dispute signals");
        }
        steps.add("Retrieve applicable policy chunks (Top-K with similarity threshold)");
        steps.add("Combine user facts, tool evidence and policy; list contradictions and missing information");
        steps.add("Recommend classification and route, calculate advisory SLA; final decision stays with a human reviewer");
        return steps;
    }
}
