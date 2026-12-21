# Synthetic sample cases and expected outputs (rules mode, seed `training-v1`)

All references are masked/synthetic. Outputs are deterministic because tool data derives from a stable hash.

| # | customerRef | Claim | Transactions | Expected classification / route | Why |
|---|-------------|-------|--------------|----------------------------------|-----|
| 1 | CUST-9F2A | UNAUTHORISED, merchant not recognised | TXN-801 (POSTED), TXN-802 (PENDING), MRC-STREAM-14 | UNAUTHORISED_TRANSACTION / FRAUD_INVESTIGATION, HIGH | new device + strong geo anomaly (device source) + customer denial (user source) -> R05 |
| 2 | CUST-1A03 | NON_DELIVERY, merchant recognised | TXN-501, MRC-SHOP-9 | MERCHANT_OR_BILLING_DISPUTE / MERCHANT_DISPUTE | R04 |
| 3 | CUST-1A03 | DUPLICATE_CHARGE | TXN-601 + TXN-602, same merchant and amount | DUPLICATE_OR_PROCESSING_ERROR / PAYMENT_OPERATIONS | R03 duplicate fingerprint |
| 4 | CUST-1A07 | UNAUTHORISED | TXN-UNKNOWN-1 (lookup miss) | INSUFFICIENT_EVIDENCE / MANUAL_REVIEW, state INCOMPLETE | R01 |
| 5 | CUST-1A03 | QUERY | TXN-701 | CUSTOMER_QUERY / SERVICE_RESOLUTION | R06 |
| 6 | CUST-1A01 | UNAUTHORISED | TXN-801 | INSUFFICIENT_EVIDENCE / MANUAL_REVIEW | R07: known device + strong geo anomaly contradict |

`TXN-UNKNOWN*` is the documented training convention for a ledger lookup miss. `TXN-902` yields an `UNAVAILABLE` authentication outcome, which is reported under `missingInformation` ("authentication challenge outcome").

## Sample request
See `docs/sample-cases/case-1-unauthorised.json`.
