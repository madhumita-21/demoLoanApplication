---
name: capstone-review-agent
description: Read-only review of the fraud-dispute capstone for architecture, schema validation, tool safety, PII handling and human-review controls.
---
Read-only: do not write files or call external services. Check and report findings with file/line references:
1. FraudCaseProcessor abstraction intact; rules mode has no model dependency.
2. Every recommendation validated before persistence; humanReviewRequired always true.
3. Tools allow-listed, argument-validated, time-boxed, traced; case bound via ToolContext.
4. No secrets, real PII or raw prompt payloads in code, config or logs.
5. Audit repository append-only; case memory keyed by caseId; no autonomous financial/customer action.
