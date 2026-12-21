# Devin Prompt Sequence Checklist (Section 9.3)

Tick each step only after you have done the human verification from section 9.4. That means reading the diff, running the build and tests, checking for secrets, and trying one happy path and one failure path.

- ☐ **1. Bootstrap:** Create the Spring Boot project structure, dependencies, README and AGENTS.md. Don't implement the AI agent yet. Add a health endpoint and a passing build.
- ☐ **2. Domain:** Implement the case, claim, evidence, recommendation and audit models plus validation. Add unit tests and synthetic sample fixtures.
- ☐ **3. Persistence:** Add repositories and migrations for case, evidence, recommendation and audit events. Demonstrate create/read and append-only audit behaviour.
- ☐ **4. Tools:** Implement the deterministic transaction, customer, device/geo, merchant, prior-dispute and SLA tools. Use a stable hash and test repeatability.
- ☐ **5. Processors:** Create `FraudCaseProcessor`, `RulesFraudCaseAgent` and mode-based selection. Add tests for each fallback rule.
- ☐ **6. Spring AI:** Implement `SpringAiFraudCaseAgent` with prompt templates, registered tools, structured-output validation and manual-review guardrails.
- ☐ **7. RAG:** Add policy ingestion, chunk metadata, embeddings, in-memory vector search, Top-K and threshold configuration, and source citations.
- ☐ **8. Memory:** Add case-scoped chat memory and a test proving no context leaks between cases.
- ☐ **9. Review:** Run the read-only review agent and address its findings. Confirm schema validation, tool safety, PII handling and human-review controls.
- ☐ **10. Optional:** On a separate branch or module, implement `LangChain4jFraudCaseAgent` against the same contract and compare five cases.

I can insert this checklist into the document, for example after section 9.3, if you want it there.

