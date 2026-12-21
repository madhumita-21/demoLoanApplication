# Payment Fraud Investigation & Dispute Resolution Agent (training capstone)

An explainable agentic assistant that helps a bank operations analyst triage a disputed card payment. It validates and masks the intake, plans the investigation, gathers evidence through approved tools, retrieves the applicable policy (RAG), recommends a route, and records every step in an append-only audit trail. **The final decision always stays with a human reviewer.** All data is synthetic; no funds, card, customer-contact or regulatory action is ever executed.

## Prerequisites
- Java 17 or newer (verified on 21); internet access for the first Maven download.
- No model key is needed for rules mode or the test suite.

## Build, test and run
```bash
./mvnw verify                                  # 57 offline tests (stub model, in-memory DB, no secrets)
SERVER_PORT=8080 ./mvnw spring-boot:run        # rules mode (default), no model needed
ANTHROPIC_API_KEY=... PROCESSOR_MODE=llm ./mvnw spring-boot:run   # AI-assisted mode
```
Open `http://localhost:8080/` for the web UI and `/actuator/health` for health. Use another `SERVER_PORT` if 8080 is busy. `DB_URL=jdbc:h2:mem:demo` gives a clean in-memory database; by default cases are stored in `./data` (git-ignored).

Copy `.env.example` for the placeholders (`ANTHROPIC_API_KEY`, `ANTHROPIC_BASE_URL`, `ANTHROPIC_MODEL`, `PROCESSOR_MODE`) and export real values in your shell. Never commit secrets.

## Configuration
`src/main/resources/application.yml`, prefix `capstone.*`: processor mode, Top-K (4), similarity threshold (0.20), tool timeout and seed, LLM attempts, memory window and retention, rule priority, SLA hours and safety flags (`allow-financial-actions=false`, `allow-customer-contact=false`).

The bundled embedding model is a local, deterministic hashed bag-of-words (`local-hashing-bow-v1`, 512 dimensions) because the Anthropic starter provides none. Documents and queries always use the same model. Swap in a real `EmbeddingModel` bean and re-tune the threshold via `/api/knowledge/search`.

## Processor modes
| | rules | llm |
|---|---|---|
| Decision | configurable rules (R01-R07), rule IDs and input facts returned | model chooses tools and explains; same validator |
| Needs a model | no | yes |
| Failure | missing evidence -> INSUFFICIENT_EVIDENCE | bad JSON -> bounded repair retry -> manual-review fallback; model down -> fallback |

Switch per request with `POST /api/cases/{id}/analyze?mode=RULES|LLM`; the default comes from `capstone.processor-mode`.

## API
| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/cases` | Create and validate a case |
| POST | `/api/cases/{id}/analyze?mode=` | Run the selected mode and persist the recommendation (idempotent per mode) |
| GET | `/api/cases/{id}` | Case, evidence, recommendation, tool trace, reviews, audit |
| POST | `/api/cases/{id}/chat` | Case-scoped follow-up question |
| POST | `/api/cases/{id}/review` | Record the human disposition |
| POST | `/api/cases/{id}/reopen`, `/close` | Audited state actions |
| POST | `/api/knowledge/ingest` | Rebuild the index or ingest/replace documents |
| GET | `/api/knowledge/search?q=` , `/documents` | Inspect chunks, scores and versions |
| GET | `/actuator/health` | Health |

```bash
curl -s -X POST localhost:8080/api/cases -H 'Content-Type: application/json' -d @docs/sample-cases/case-1-unauthorised.json
curl -s -X POST localhost:8080/api/cases/CASE-YYYY-NNNNNN/analyze
curl -s -X POST localhost:8080/api/cases/CASE-YYYY-NNNNNN/review -H 'Content-Type: application/json' \
  -d '{"disposition":"ACCEPTED","reason":"Evidence reviewed","reviewer":"rev-01"}'
```

## Architecture (summary)
```
Web UI / REST -> FraudCaseController -> FraudCaseService (state machine, audit, persistence)
                                          |-- FraudCaseProcessor
                                          |     |-- RulesFraudCaseAgent    (no model)
                                          |     '-- SpringAiFraudCaseAgent (ChatClient, prompts, tools, validation, fallback)
                                          |-- EvidenceToolkit (8 allow-listed tools, deterministic mock source, traces)
                                          |-- PolicyKnowledgeService (chunk, embed, Top-K + threshold, citations)
                                          |-- CaseChatService + CaseMemoryService (memory keyed by caseId)
                                          '-- AuditService (append-only) / JPA repositories (H2)
```
Packages: `fraudcase/{api,domain,application,agent,tools,knowledge,persistence,config}`. Prompts are in `src/main/resources/prompts`, synthetic policy documents in `src/main/resources/knowledge`, the single-page UI in `src/main/resources/static`.

## Safety controls
Human review always required (validator rejects otherwise); blocked actions listed in every case view; masked identifiers; card numbers and emails rejected; untrusted-data delimiters, injection detection and policy-chunk quarantine; allow-listed, time-boxed, traced tools bound to the case; append-only audit; case-isolated memory; secrets only from the environment.

## Tests
`RulesFraudCaseAgentTest`, `SpringAiFraudCaseAgentTest`, `PolicyKnowledgeServiceTest`, `CaseMemoryIsolationTest`, `CaseChatLlmModeIntegrationTest`, `FraudCaseApiIntegrationTest`, `RecommendationValidatorTest`, `DeterministicEvidenceSourceTest` cover the required scenarios T01-T12. Browser evidence is in `docs/ui-test-evidence/`.

## Documentation
- `docs/APPLICATION_FLOW.md` - end-to-end flow
- `docs/DEMO_SCRIPT.md` - step-by-step business demo
- `docs/demo-evidence/` - recorded walkthrough (Word document, screenshots, scripts)
- `docs/sample-cases/` - sample requests and expected outputs
- `AGENTS.md` - engineering, security and verification rules

## Self-review
- **Agentic:** plan -> act (tools) -> observe -> retrieve -> reason -> validate -> persist; the model is optional.
- **Failure behaviour:** tool failure -> missing information and `INCOMPLETE`; no policy -> abstain; model failure -> manual-review fallback; unexpected error -> `ERROR` (retryable).
- **Not done / residual risk:** no authentication or authorisation; schema generated by Hibernate (no migrations); chat memory is in process; lexical local embeddings; no circuit breaker; optional LangChain4j and Chroma not implemented.
- **Before real bank use:** identity and access control, encrypted storage and retention, an approved model endpoint, production embeddings and policy governance, migrations, observability and a model-risk review.
