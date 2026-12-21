# Project Flow Summary: Intelligent Payment Fraud Investigation & Dispute Resolution Agent

## What it is
A BFS capstone. You build a Java (Spring Boot + Spring AI) agentic assistant that helps a bank analyst triage a disputed payment. It gathers evidence through tools, retrieves the relevant policy (RAG) and recommends an investigation route. It keeps an audit trail, and **a human always makes the final decision**. All data is synthetic or masked. LangChain4j is an optional comparison, and Spring AI is the required baseline.

## End-to-end flow (the core of the project)
1. **Create the case.** Validate the intake fields and mask customer identifiers. The case ID is generated server-side.
2. **Classify the intent** and draft a short investigation plan.
3. **Call approved tools** for transaction details, customer risk, device/geo, merchant risk, prior disputes and SLA.
4. **Retrieve policy chunks** from the knowledge pack, recording source metadata and similarity scores.
5. **Combine** user facts, tool evidence and policy context, and flag contradictions and missing evidence.
6. **Generate a schema-valid recommendation** with classification, risk, route, rationale and citations.
7. **Persist** the case, evidence, retrieved chunks, tool trace and a human-review-required flag.
8. **Follow-up chat and review.** The case has its own memory. The reviewer records the final disposition, which is audited.

**Case states:** NEW → ENRICHING → READY_FOR_REVIEW or INCOMPLETE → UNDER_REVIEW → RESOLVED. ERROR is also a state, and can go back to ENRICHING after a retry or correction.

## Key design points
- **Classifications and routes:**
  - Unauthorised transaction goes to the fraud investigation queue.
  - Merchant or billing dispute goes to the merchant dispute queue.
  - Duplicate or processing error goes to payment operations.
  - Customer query goes to service resolution.
  - Insufficient evidence goes to manual review.
- **Two interchangeable modes** share one `FraudCaseProcessor` interface. The LLM mode uses prompts, tools, memory and RAG. The deterministic rules mode needs no model and returns the rule IDs that fired.
- **Architecture layers:** REST API, orchestration (service + processor), AI, knowledge/RAG, tools (deterministic mocks), data (relational store + audit) and optional MCP integration.
- **API:** `/api/cases` (create), `/analyze`, `/chat`, `/review`, `/api/knowledge/ingest` and `/search`, and `/actuator/health`.
- **Guardrails:**
  - `humanReviewRequired` is always true.
  - Output is schema-validated.
  - There is no hidden chain-of-thought.
  - There are no financial actions or customer contact.
  - Prompt-injection and memory-leak tests are required.
  - RAG must abstain when no policy chunk scores above the threshold (example config: top-k 4, similarity 0.72).

## How you build it
- **Devin-assisted playbook:** Use AGENTS.md rules, a test skill and a read-only review sub-agent. Follow 10 prompts in order: bootstrap, domain, persistence, tools, processors, Spring AI, RAG, memory, review, then optional LangChain4j. Verify the diff, tests and secrets after each prompt.
- **Phases 0–7:** Plan, foundation, deterministic core, Spring AI agent, grounding and memory, hardening, demo, optional extension.
- **Definition of done:**
  - The app builds from the documented commands.
  - At least 5 synthetic cases and 4 distinct tools are covered.
  - Rules mode works without a model.
  - LLM mode returns valid output or falls back to manual review.
  - RAG returns citations and abstains when needed.
  - Memory is isolated by case.
  - Human disposition is persisted.

## Testing and grading
- **Tests:** 12 scenarios (T01–T12). They cover fraud, merchant, duplicate, tool-down, no-policy, contradiction, rules-only, memory isolation, malformed JSON, prompt injection, repeatability and reviewer override.
- **Rubric (100 pts):**
  - Agentic flow and prompts: 15
  - Tools: 15
  - RAG: 15
  - Business workflow: 10
  - Architecture: 10
  - Memory and persistence: 10
  - Testing: 10
  - Responsible AI: 10
  - Demo and self-review: 5
  - Up to 5 bonus points for LangChain4j or Chroma.
- **Automatic red flags:** a renamed copy of another project, a plain chatbot with no tools or RAG, and missing validation or a human-review flag.

## Submission
Submit a README, AGENTS.md, code and tests, a placeholder-only env example, a prompt log, an architecture diagram, sample cases, a self-review and a 10-step demo. The sample pack includes a case JSON, the expected behaviour and a synthetic policy header.

