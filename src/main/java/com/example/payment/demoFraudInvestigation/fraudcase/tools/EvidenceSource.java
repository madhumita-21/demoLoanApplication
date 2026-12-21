package com.example.payment.demoFraudInvestigation.fraudcase.tools;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.AccountAgeBand;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.TransactionInput;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.*;
import java.util.List;

/** Port for evidence systems. The training implementation is deterministic; adapters must keep this contract. */
public interface EvidenceSource {
    String name();

    TransactionDetails transaction(TransactionInput txn, List<TransactionInput> caseTransactions);

    CustomerRiskSignals customer(String customerRef, AccountAgeBand band);

    DeviceGeoSignals deviceGeo(String customerRef);

    MerchantRiskSignals merchant(String merchantRef);

    PriorDisputes priorDisputes(String customerRef);
}
