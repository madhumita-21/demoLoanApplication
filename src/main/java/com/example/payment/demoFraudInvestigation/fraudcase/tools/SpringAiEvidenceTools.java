package com.example.payment.demoFraudInvestigation.fraudcase.tools;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.ToolRun;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.*;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * Spring AI adapter exposing the allow-listed EvidenceToolkit to the model. The case is bound through
 * ToolContext (never through model-supplied arguments), so the model cannot read another case's data.
 */
public class SpringAiEvidenceTools {
    public static final String RUN_KEY = "toolRun";
    private final EvidenceToolkit toolkit;

    public SpringAiEvidenceTools(EvidenceToolkit toolkit) {
        this.toolkit = toolkit;
    }

    private static ToolRun run(ToolContext ctx) {
        Object run = ctx.getContext().get(RUN_KEY);
        if (!(run instanceof ToolRun r)) throw new IllegalStateException("No case bound to tool call");
        return r;
    }

    @Tool(name = "getTransactionDetails", description = "Retrieve status, channel, authentication outcome and timeline of one disputed transaction of the current case.")
    public ToolResult<TransactionDetails> getTransactionDetails(@ToolParam(description = "Masked transaction reference from the case") String transactionId, ToolContext ctx) {
        return toolkit.getTransactionDetails(run(ctx), transactionId);
    }

    @Tool(name = "getCustomerRiskSignals", description = "Return account-age band and behavioural anomaly signals for the current case customer.")
    public ToolResult<CustomerRiskSignals> getCustomerRiskSignals(ToolContext ctx) {
        return toolkit.getCustomerRiskSignals(run(ctx));
    }

    @Tool(name = "checkDeviceAndGeoSignals", description = "Compare the transaction device and location with the customer's recent known patterns.")
    public ToolResult<DeviceGeoSignals> checkDeviceAndGeoSignals(ToolContext ctx) {
        return toolkit.checkDeviceAndGeoSignals(run(ctx));
    }

    @Tool(name = "getMerchantRiskSignals", description = "Return the training-only risk profile of a merchant that appears in the current case.")
    public ToolResult<MerchantRiskSignals> getMerchantRiskSignals(@ToolParam(description = "Masked merchant reference from the case") String merchantRef, ToolContext ctx) {
        return toolkit.getMerchantRiskSignals(run(ctx), merchantRef);
    }

    @Tool(name = "getPriorDisputes", description = "Summarise recent dispute frequency of the current case customer by lookback band.")
    public ToolResult<PriorDisputes> getPriorDisputes(ToolContext ctx) {
        return toolkit.getPriorDisputes(run(ctx));
    }

    @Tool(name = "calculateCaseSla", description = "Calculate the advisory target handling time for a recommended route and risk level.")
    public ToolResult<CaseSla> calculateCaseSla(@ToolParam(description = "One of FRAUD_INVESTIGATION, MERCHANT_DISPUTE, PAYMENT_OPERATIONS, SERVICE_RESOLUTION, MANUAL_REVIEW") String route,
                                                @ToolParam(description = "One of LOW, MEDIUM, HIGH") String riskLevel, ToolContext ctx) {
        return toolkit.calculateCaseSla(run(ctx), route, riskLevel);
    }

    @Tool(name = "retrievePolicyEvidence", description = "Search approved policy documents. Returns chunks with source, section, chunkId and similarity score. Empty means no policy evidence exists.")
    public ToolResult<PolicyEvidence> retrievePolicyEvidence(@ToolParam(description = "Short natural-language policy query") String query, ToolContext ctx) {
        return toolkit.retrievePolicyEvidence(run(ctx), query);
    }

    @Tool(name = "saveAuditEvent", description = "Append a short agent note to the case audit trail. Does not change any case state.")
    public ToolResult<AuditReceipt> saveAuditEvent(@ToolParam(description = "AGENT_NOTE or EVIDENCE_REQUEST") String eventType,
                                                   @ToolParam(description = "Short note without personal data") String note, ToolContext ctx) {
        return toolkit.saveAuditEvent(run(ctx), eventType, note);
    }
}
