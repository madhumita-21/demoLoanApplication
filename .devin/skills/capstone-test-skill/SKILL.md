---
name: capstone-test-skill
description: Generate unit-test outlines, edge cases and deterministic fixtures for a class or user story of the fraud-dispute capstone. Read source; create or update tests only.
---
Read the target class under `src/main/java`, then create or update tests under `src/test/java` only.
- Reuse `TestKit` (stub evidence source, in-memory trace/audit sinks) and `StubChatModel`; never call a live model.
- Cover: happy path, each rule/validation branch, missing evidence, tool failure, prompt-injection text, and `humanReviewRequired=true`.
- Do not modify production code, disable tests, or add secrets.
