# UI Test Summary - tabbed UI, Rules mode and LLM mode

**Date:** 2026-12-20  **Browser:** Google Chrome 154 (headless, 1400x900) driven by Playwright (Python)
**Script:** `ui_test.py` (no secrets; the server under test gets its configuration from its own environment)
**Servers:** rules mode on :8099 (`PROCESSOR_MODE=rules`), LLM mode on :8098 (`PROCESSOR_MODE=llm`, live model through the configured gateway). Each used a fresh in-memory H2 database.

| Mode | Checks | Passed | Failed | Evidence |
|---|---|---|---|---|
| Rules | 37 | 37 | 0 | `rules-mode/` (18 screenshots + `results.json`) |
| LLM (live model) | 37 | 37 | 0 | `llm-mode/` (17 screenshots + `results.json`) |
| Backend suite (`./mvnw verify`) | 57 | 57 | 0 | last run before the tab change; only `index.html` changed since |

## Tab navigation rules (what the tests assert)
| Tab | Unlocks when | Locked state |
|---|---|---|
| 1 Intake | always | - |
| 2 Analysis | a case exists | locked until a case is created |
| 3 Evidence & tools, 4 Policy (RAG), 5 Case chat, 6 Human review | a recommendation exists | locked until an analysis has run |
| 7 Audit trail | a case exists | locked until a case is created |

Newly unlocked tabs show a pulsing green dot until visited. The UI opens Analysis automatically after case creation or "Open case". Creating a new case re-locks the recommendation tabs.

## Scenario flow (same journey in both modes)
| # | Step | Expected | Rules | LLM |
|---|---|---|---|---|
| S01 | Open page | Only Intake tab enabled and shown; 6 tabs locked and not clickable | PASS | PASS |
| S02 | Load sample, enter dates | Form filled, fixed `CUST-`/`TXN-`/`MRC-` prefixes | PASS | PASS |
| S03 | Type `9f2a-@!` in customer ref | Auto-uppercase, invalid characters stripped | PASS | PASS |
| S04 | Card number in statement | Inline warning, creation blocked, tabs stay locked; clears after fix | PASS | PASS |
| S05 | Empty amount + duplicate ID in row 2 | Duplicate highlighted, row-level message, remove and re-add row work | PASS | PASS |
| S06 | Create case | State NEW; Analysis + Audit unlock; auto-opens Analysis; customer ref masked in header | PASS | PASS |
| S07 | Analyse (rules / LLM) | Steps New, Enriching, Ready for review; all 7 tabs unlock; humanReviewRequired=true; Evidence tab shows >=4 tools; Policy tab shows chunks with scores | PASS | PASS |
| S08 | Run the other mode | Rules run: LLM with no key falls back to MANUAL_REVIEW (failure path). LLM run: rules result alongside | PASS | PASS |
| S09 | Chat tab | Rules: deterministic summary ("no model used"). LLM: model answer | PASS | PASS |
| S10 | Review tab | MODIFIED without route blocked; then recorded; 5 steps shown; Analyse disabled; Reopen enabled | PASS | PASS |
| S11 | Audit tab | Required event types present; ids strictly increasing | PASS | PASS |
| S12 | Reopen | Audited; state ENRICHING; steps shrink to New, Enriching | PASS | PASS |
| S13 | Reload, open case by ID, policy search | Tabs relock on a fresh page, unlock for the opened case; irrelevant query abstains; relevant query returns cited chunks | PASS | PASS |
| S14 | Create a new case | Evidence/Policy/Chat/Review tabs relock | PASS | PASS |
| S15 | Console / HTTP errors | None (favicon excluded) | PASS | PASS |

## Mode-specific results
- **Rules:** FRAUD_INVESTIGATION, HIGH, confidence 0.8, rule `R05-FRAUD-SIGNALS`, citations `cdp-032` and `fec-044`.
- **LLM (live model):** schema-valid recommendation with no fallback banner: UNAUTHORISED_TRANSACTION -> FRAUD_INVESTIGATION, HIGH, confidence 0.6 (the validator ceiling when signals contradict: TXN-802 passed an authentication challenge despite the customer's denial). The model chose its own tools, cited `cdp-032`, `fec-041` and `fec-042`, and listed contradictions and missing information.

## Findings during this round
- The first tab design used a lock emoji that rendered as an empty box in headless Chrome; replaced with "(locked)" text.
- Earlier rounds found and fixed: `[object HTMLDivElement]` rendering, a cramped transaction table, and favicon 404 stack traces in the logs.

## Limits of this evidence
- One browser (Chrome), desktop viewport only; mobile and cross-browser not tested.
- LLM output is non-deterministic: this shows the path works against the live model, not that every run gives the same route or confidence.
- The sample case only; other classifications are covered by the API integration tests.
