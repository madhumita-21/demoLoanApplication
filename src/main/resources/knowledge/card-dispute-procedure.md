documentId: BFS-CARD-DISPUTE-001
chunkPrefix: cdp
version: 1.0
status: TRAINING_ONLY
effectiveDate: 2026-01-01
owner: Fraud & Dispute Operations Learning Team
approvedFor: Capstone laboratory use

# Card-not-present dispute procedure (synthetic training document)

## 3.1 Intake and identity of the claim
Confirm the customer consent to investigate, the masked customer reference and every disputed transaction reference. Record whether the cardholder still possesses the card and whether the merchant is recognised. Missing fields must be listed as missing information and never assumed.

## 3.2 Unrecognised card-not-present transaction
When the customer does not recognise an online card-not-present purchase and still holds the card, collect transaction authentication outcome, device and geo signals, customer behavioural signals and merchant risk indicators. If device or location anomalies are present together with the customer denial, recommend the fraud investigation queue for human review. A pending and a posted transaction from the same merchant are handled in one case.

## 3.3 Authentication evidence
The outcome of the authentication challenge (for example a failed or skipped challenge) is a key unauthorised-use indicator. When the outcome is unavailable, list authentication challenge outcome as missing information and request it before a final disposition.

## 3.4 Human review boundary
The assistant only recommends a route. A human reviewer records the final disposition. Blocking a card, refunding, issuing credit, filing a report or contacting the customer is never performed automatically.
