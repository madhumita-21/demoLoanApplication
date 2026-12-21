documentId: BFS-SLA-006
chunkPrefix: sla
version: 1.0
status: TRAINING_ONLY
effectiveDate: 2026-01-01
owner: Fraud & Dispute Operations Learning Team
approvedFor: Capstone laboratory use

# Case prioritisation and SLA guide (synthetic training document)

## 6.1 Queues and target handling times
Each route has a target handling time in hours defined in configuration: fraud investigation, merchant dispute, payment operations, service resolution and manual review. The target is calculated from the report time.

## 6.2 Priority adjustments
High risk cases receive a shortened target handling time. Pending transactions that may post soon raise the priority of the case. The SLA is advisory and calculated by the tool, not by the model.

## 6.3 Customer query cases
When the customer reports no loss and only asks for an explanation or transaction details, route to the service resolution queue with the longest target handling time.
