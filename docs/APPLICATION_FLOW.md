# Application Flow

End-to-end flow of the Payment Fraud Investigation & Dispute Resolution Agent (training capstone). Recommendations are advisory; a human reviewer owns the final disposition.

## 1. High-level flow

```
Service agent            Investigator / System                         Reviewer              Auditor
     |                           |                                        |                    |
 1. Create case  ---> validate + persist (NEW)                            |                    |
     |                  |                                                 |                    |
     |            2. Analyze  (NEW -> ENRICHING)                          |                    |
     |                  |-- plan                                          |                    |
     |                  |-- retrieve policy (RAG, Top-K + threshold)      |                    |
     |                  |-- processor: RULES  or  LLM (tools)             |                    |
     |                  |-- validate recommendation                       |                    |
     |                  '-- persist -> READY_FOR_REVIEW | INCOMPLETE      |                    |
     |                                                                    |                    |
     |            3. Follow-up chat (case-scoped memory)                  |                    |
     |                                                                    |                    |
     |                                          4. Review -> UNDER_REVIEW -> RESOLVED          |
     |                                                                    |                    |
     '------------- every step appends an immutable audit event ---------------------------> 5. Inspect
```

## 2. Step by step

### Step 1 - Create case (`POST /api/cases`)
1. Bean validation: required fields, positive amount, allowed currency/status/channel values, masked reference patterns (`CUST-XXXX`, `TXN-...`, `MRC-...`).
2. `FraudCaseService.create` rejects: duplicate `transactionId` in the case, card numbers or emails in free text.
3. Server generates `caseId` (`CASE-YYYY-NNNNNN`), saves `FraudCase` (state `NEW`) and one `TransactionClaim` per transaction.
4. Audit: `CASE_CREATED`; plus `INPUT_FLAGGED` if the text looks like an instruction-injection attempt (the text is still treated as data only).

### Step 2 - Analyze (`POST /api/cases/{id}/analyze?mode=RULES|LLM`)
1. **Guards:** `RESOLVED`/`CLOSED` cases return 409. If a recommendation of the same mode already exists in `READY_FOR_REVIEW`/`UNDER_REVIEW`, it is returned unchanged (idempotent). An in-flight lock prevents concurrent runs.
2. **State:** `NEW`/`INCOMPLETE`/`ERROR`/`READY_FOR_REVIEW`/`UNDER_REVIEW` -> `ENRICHING` (audited).
3. **Plan:** `InvestigationPlanner` classifies the initial intent and builds a short step list (audit `PLAN_CREATED`). The tool set depends on the claim (a plain query uses fewer tools).
4. **Context:** a `ToolRun` carries the case facts and collects traces, evidence, contradictions and missing information.
5. **Policy retrieval:** `retrievePolicyEvidence` queries the in-memory vector store (Top-K, similarity threshold). Chunks keep source, section, chunk ID, version and score.
6. **Processor** (`FraudCaseProcessor`, chosen by mode):

   | | RULES (`RulesFraudCaseAgent`) | LLM (`SpringAiFraudCaseAgent`) |
   |---|---|---|
   | Evidence | Calls all planned tools itself | Model selects tools through the Spring AI adapter; case bound by `ToolContext` |
   | Decision | Configurable rule priority (R01..R07); lists rule IDs + input facts | Model returns JSON; parsed and validated |
   | Failure | Missing evidence -> `INSUFFICIENT_EVIDENCE` | Bad JSON -> repair retry (bounded) -> manual-review fallback; model down -> manual-review fallback |
   | Policy absent | Rule `R02` -> manual review | Model is not called; manual review |

   Rules in default priority: `R01-MISSING-EVIDENCE`, `R02-NO-POLICY`, `R07-CONTRADICTION`, `R03-DUPLICATE`, `R04-MERCHANT-DISPUTE`, `R06-CUSTOMER-QUERY`, `R05-FRAUD-SIGNALS`.
7. **Tools** (`EvidenceToolkit`): each call is allow-listed, argument-checked, time-boxed, and recorded as a `ToolTrace` (request hash only) and a `TOOL_CALLED` audit event. Data comes from a deterministic hash of the seed and masked reference, so results are reproducible.
8. **Validation** (`RecommendationValidator`): known enums, route matches classification, `humanReviewRequired=true`, evidence present (or explicit insufficient outcome), citations exist among retrieved chunks, no "action executed" claims, no unsupported fraud claim, reduced confidence on contradictions.
9. **Persist:** recommendation, citations, retrieved chunks, evidence items, run config (mode, model, prompt version, seed, Top-K, threshold) -> audit `RECOMMENDATION_CREATED`.
10. **State:** `READY_FOR_REVIEW`, or `INCOMPLETE` when the transaction lookup failed. Any unexpected error -> `ERROR` (retryable), with a safe error message.

### Step 3 - Read the case (`GET /api/cases/{id}`)
Returns case summary, transactions, evidence, latest recommendation (with plan, run config, retrieved chunks), history IDs, tool trace, reviews, the audit sequence and the list of blocked automatic actions.

### Step 4 - Follow-up chat (`POST /api/cases/{id}/chat`)
- LLM mode: system prompt carries the case context and policy retrieved for the question; `MessageChatMemoryAdvisor` uses the `caseId` as conversation ID, so memory never crosses cases (window size and retention are configurable). If the model fails, a deterministic case summary is returned.
- Rules mode: returns the deterministic case summary without calling a model.
- Audit: `CHAT_QUESTION` (hash only).

### Step 5 - Human review (`POST /api/cases/{id}/review`)
1. Allowed from `READY_FOR_REVIEW` / `UNDER_REVIEW` (the former is moved to `UNDER_REVIEW` first).
2. Dispositions: `ACCEPTED` (final route = recommended), `MODIFIED` (requires `finalRoute`), `MORE_INFO_REQUESTED` (-> `ENRICHING`), `REJECTED`.
3. Saves `HumanReview` without touching the original recommendation; audit `REVIEW_RECORDED`; state -> `RESOLVED` (or `ENRICHING`).
4. `POST .../reopen` (RESOLVED -> ENRICHING) and `.../close` are audited human actions.

### Step 6 - Policy knowledge (`/api/knowledge/*`)
- Startup (and `POST /ingest`) reads `resources/knowledge/*.md`, requires document ID, version, status, effective date, owner, `approvedFor`; splits into section chunks with metadata; embeds with the local hashing model; stores in `SimpleVectorStore`.
- Posting a document with an existing ID replaces its old chunks (stale-document replacement). Chunks with instruction-like text are quarantined and never indexed.
- `GET /search?q=` shows chunks and scores for tuning.

## 3. Case state machine

```
NEW -> ENRICHING -> READY_FOR_REVIEW -> UNDER_REVIEW -> RESOLVED
          |  ^            |                  |             |
          |  |            '-> ENRICHING      '-> ENRICHING '-> ENRICHING (reopen)
          v  |
       INCOMPLETE -> ENRICHING | CLOSED
       ERROR      -> ENRICHING (retry)
```
The application, never the model, performs every transition, and each one is audited.

## 4. Components and responsibilities

| Component | Role |
|---|---|
| `FraudCaseController`, `KnowledgeController`, `GlobalExceptionHandler` | Thin REST layer; stable error contract (`code`, `message`, `details`) |
| `FraudCaseService` | Orchestration, persistence, state transitions, views |
| `FraudCaseProcessor` | Common interface: `RulesFraudCaseAgent`, `SpringAiFraudCaseAgent` |
| `EvidenceToolkit` / `SpringAiEvidenceTools` | Framework-neutral tool catalogue / Spring AI adapter |
| `EvidenceSource` | Port for evidence systems; `DeterministicEvidenceSource` is the training mock |
| `PolicyKnowledgeService`, `HashingEmbeddingModel` | Ingestion, chunking, embeddings, search, citations |
| `CaseChatService`, `CaseMemoryService` | Case-scoped conversation and retention |
| `AuditService`, `JpaTraceSink` | Append-only audit and tool traces |
| `RecommendationValidator` | Schema and safety checks before persistence/display |

## 5. Where each fact comes from

- **User:** intake fields, statement and claim.
- **Tools:** transaction, customer risk, device/geo, merchant, prior disputes, SLA (deterministic mocks).
- **RAG:** policy chunks with source, section, chunk ID and score.
- **Model (LLM mode only):** interpretation and rationale, constrained by the schema and validated.

## 6. Failure behaviour

| Failure | Result |
|---|---|
| Transaction lookup unavailable | `INSUFFICIENT_EVIDENCE`, manual review, case `INCOMPLETE`, no fabricated details |
| Other tool fails or times out | Recorded as failed trace; listed under missing information |
| No policy above threshold | Manual review; response states policy evidence was not found |
| Contradictory signals | Listed; confidence capped or manual review |
| Malformed model JSON | Bounded repair retry, then manual-review fallback; raw output never exposed |
| Model endpoint down | Manual-review fallback; rules mode still works |
| Unexpected exception | Case -> `ERROR`, safe message, retry allowed |

## 7. Safety boundaries

Human review is always required. The system never blocks a card, refunds or credits, moves funds, files a report or contacts a customer; these appear as blocked actions in every case view. Case text, tool output and policy text are treated as untrusted data in prompts.
