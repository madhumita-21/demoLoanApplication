documentId: BFS-DUPLICATE-003
chunkPrefix: dtg
version: 1.0
status: TRAINING_ONLY
effectiveDate: 2026-01-01
owner: Fraud & Dispute Operations Learning Team
approvedFor: Capstone laboratory use

# Duplicate transaction handling guide (synthetic training document)

## 1.1 Detecting duplicate processing
A duplicate fingerprint exists when two transactions share the same merchant, amount and currency within a short time window. A duplicate or processing error is routed to the payment operations queue for investigation of double presentment.

## 1.2 Pending versus posted duplicates
A pending authorisation that matches a posted transaction may be an authorisation hold rather than a second charge. Payment operations confirms whether the hold will expire or the charge is a genuine duplicate presentment.

## 1.3 Evidence to cite
Cite the matching fingerprint, both transaction references, their timestamps and statuses. Do not treat a duplicate as unauthorised use unless the customer also denies the merchant.
