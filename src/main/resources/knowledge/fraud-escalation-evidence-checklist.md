documentId: BFS-FRAUD-ESCALATION-004
chunkPrefix: fec
version: 1.0
status: TRAINING_ONLY
effectiveDate: 2026-01-01
owner: Fraud & Dispute Operations Learning Team
approvedFor: Capstone laboratory use

# Fraud escalation and evidence checklist (synthetic training document)

## 4.1 Escalation criteria
Escalate to fraud investigation when several independently sourced high severity signals agree, for example a new device, a strong geo anomaly or impossible travel, a failed authentication challenge, a customer spend velocity spike, or a high-risk merchant profile together with the customer denial.

## 4.2 Evidence checklist
Checklist: transaction details and status, authentication challenge outcome, device and geo comparison, customer behavioural signals, merchant risk flags, prior dispute history, customer statement and consent. Every item present or missing is recorded.

## 4.3 Contradictory signals
When signals contradict each other, for example a known device with a strong geo anomaly, list the contradiction, lower confidence and send the case for manual review instead of forcing a classification.

## 4.4 Insufficient evidence
When required evidence is unavailable or the transaction lookup fails, the outcome is insufficient evidence with a manual review route and an evidence request. Never invent transaction details.
