"""End-to-end UI test (Playwright + system Chrome) for the tabbed UI.
Usage: ui_test.py <rules|llm> <base_url> <out_dir>
No secrets are read or written here; the server under test gets its configuration from its own environment."""
import json, sys
from playwright.sync_api import sync_playwright

mode, base, out = sys.argv[1], sys.argv[2], sys.argv[3]
results, console_errors, n = [], [], [0]
TABS = ["intake", "secAnalysis", "secEvidence", "secPolicy", "secChat", "secReview", "secAudit"]

def check(name, cond, detail=""):
    results.append({"step": name, "result": "PASS" if cond else "FAIL", "detail": str(detail)[:300]})
    print(("PASS " if cond else "FAIL ") + name + (" - " + str(detail)[:160] if detail else ""), flush=True)

def shot(page, label, full=False):
    n[0] += 1
    page.evaluate("window.scrollTo(0,0)")
    page.wait_for_timeout(450)
    page.screenshot(path=f"{out}/{n[0]:02d}_{label}.png", full_page=full)

def tabs_enabled(page): return [t for t in TABS if not page.locator(f"#tab_{t}").is_disabled()]
def active_tab(page): return page.evaluate("document.querySelector('section.pane.active').id")
def go(page, tab):
    page.click(f"#tab_{tab}")
    page.wait_for_function("(t)=>document.querySelector('section.pane.active').id===t", arg=tab, timeout=5000)
def badge(page): return page.inner_text("#stateBadge").strip()
def steps(page): return page.locator("#steps span").all_inner_texts()
def wait_state(page, wanted, timeout=150000):
    page.wait_for_function("(w)=>document.getElementById('stateBadge').textContent.trim()===w", arg=wanted, timeout=timeout)

def fill_row(page, row, tid, ts, amount, merchant, status):
    r = page.locator(f"#txnTable tbody tr:nth-child({row})")
    r.locator("input").nth(0).fill(tid)
    r.locator("input[type=datetime-local]").fill(ts)
    r.locator("input").nth(2).fill(amount)
    r.locator("input").nth(3).fill(merchant)
    r.locator("select").nth(2).select_option(status)

with sync_playwright() as p:
    browser = p.chromium.launch(channel="chrome", headless=True)
    page = browser.new_page(viewport={"width": 1400, "height": 900})
    page.on("pageerror", lambda e: console_errors.append(str(e)))
    page.on("console", lambda m: console_errors.append(m.text) if m.type == "error" and "Failed to load resource" not in m.text else None)
    page.on("response", lambda r: console_errors.append(f"{r.status} {r.url}") if r.status >= 400 and "favicon" not in r.url else None)
    page.goto(base)

    # S01 initial: only Intake tab is active/enabled
    check("S01 initial: only Intake tab enabled, other 6 tabs locked, Intake pane shown", tabs_enabled(page) == ["intake"] and active_tab(page) == "intake" and steps(page) == ["Intake"], tabs_enabled(page))
    check("S01b locked tabs cannot be clicked", all(page.locator(f"#tab_{t}").is_disabled() for t in TABS[1:]))
    shot(page, "initial_only_intake_tab")

    # S02 sample + dates
    page.click("text=Load sample")
    page.fill("#reportedAt", "2026-12-20T10:30")
    fill_row(page, 1, "801", "2026-12-19T09:15", "249.90", "STREAM-14", "POSTED")
    fill_row(page, 2, "802", "2026-12-19T09:40", "89.00", "STREAM-14", "PENDING")
    check("S02 load sample fills form (2 txn rows, fixed prefixes)", page.locator("#txnTable tbody tr").count() == 2 and page.input_value("#custSuffix") == "9F2A")
    shot(page, "sample_loaded")

    # S03/S04 masking + PII guard
    page.fill("#custSuffix", "9f2a-@!")
    check("S03 customer ref auto-uppercases and strips invalid chars", page.input_value("#custSuffix") == "9F2A-", page.input_value("#custSuffix"))
    page.fill("#custSuffix", "9F2A")
    page.fill("#statement", "My card 4111 1111 1111 1111 was used")
    check("S04 card number in statement is flagged", page.locator("#stmtErr").is_visible(), page.inner_text("#stmtErr"))
    shot(page, "pii_blocked")
    page.click("#btnCreate")
    check("S04b create blocked while PII present (other tabs stay locked)", tabs_enabled(page) == ["intake"] and page.locator("#txnErr").is_visible(), page.inner_text("#txnErr"))
    page.fill("#statement", "I do not recognise two online purchases and I still have my card.")
    check("S04c warning clears after fixing text", not page.locator("#stmtErr").is_visible())

    # S05 transaction validation / remove / re-add
    page.locator("#txnTable tbody tr:nth-child(2) input").nth(2).fill("")
    page.locator("#txnTable tbody tr:nth-child(2) input").nth(0).fill("801")
    check("S05a duplicate transaction ID highlighted", "err" in (page.locator("#txnTable tbody tr:nth-child(2) input").nth(0).get_attribute("class") or ""))
    page.click("#btnCreate")
    msg = page.inner_text("#txnErr")
    check("S05b row-level validation message shown", "Row 2" in msg, msg)
    shot(page, "txn_validation_errors")
    page.locator("#txnTable tbody tr:nth-child(2) button.danger").click()
    check("S05c remove row works", page.locator("#txnTable tbody tr").count() == 1)
    page.click("text=+ Add transaction")
    fill_row(page, 2, "802", "2026-12-19T09:40", "89.00", "STREAM-14", "PENDING")
    check("S05d re-add row works", page.locator("#txnTable tbody tr").count() == 2)
    shot(page, "txn_fixed")

    # S06 create -> Analysis + Audit unlock, auto-navigate to Analysis
    page.click("#btnCreate")
    wait_state(page, "NEW", 20000)
    case_id = page.inner_text("#caseLabel").split(" ")[0]
    check("S06 case created: Analysis + Audit tabs unlock, Evidence/Policy/Chat/Review stay locked, auto-opens Analysis",
          tabs_enabled(page) == ["intake", "secAnalysis", "secAudit"] and active_tab(page) == "secAnalysis" and steps(page) == ["New"], f"{case_id} {tabs_enabled(page)}")
    check("S06b customer reference masked in header", "\u2022" in page.inner_text("#caseLabel"), page.inner_text("#caseLabel"))
    shot(page, "case_created_analysis_tab_NEW")

    # S07 analysis
    first_btn, first_label = ("#btnRules", "RULES") if mode == "rules" else ("#btnLlm", "LLM")
    page.click(first_btn)
    page.wait_for_timeout(300)
    if mode == "rules":
        shot(page, "analysing_in_progress")
    wait_state(page, "READY_FOR_REVIEW")
    tags = page.locator("#recBox .tag").all_inner_texts()
    rec_text = page.inner_text("#recBox")
    fallback = page.locator("#recBox .banner").count() > 0
    check(f"S07 {first_label} analysis -> READY_FOR_REVIEW; steps New, Enriching, Ready for review", steps(page) == ["New", "Enriching", "Ready for review"], steps(page))
    check("S07b all 7 tabs unlocked after the recommendation exists", tabs_enabled(page) == TABS, tabs_enabled(page))
    check("S07c humanReviewRequired=true shown", "humanReviewRequired=true" in tags, tags)
    check(f"S07d recommendation mode tag is {first_label}", first_label in tags, tags)
    check("S07h no raw '[object' text rendered", "[object" not in page.inner_text("body"))
    if mode == "rules":
        check("S07e rules route FRAUD_INVESTIGATION with rule R05 and citation cdp-032", "\u2192 FRAUD_INVESTIGATION" in tags and "R05-FRAUD-SIGNALS" in rec_text and "cdp-032" in rec_text, tags)
    else:
        route = [t for t in tags if t.startswith("\u2192")]
        check("S07e LLM returned a schema-valid model recommendation (no fallback banner)", bool(route) and not fallback and "schema VALID" in tags, {"tags": tags, "fallback": fallback})
        print("LLM_DETAIL", json.dumps({"tags": tags, "fallback_banner": fallback}), flush=True)
    shot(page, f"analysis_{first_label}_result", full=True)

    go(page, "secEvidence")
    distinct = set(page.locator("#trace tbody tr td:nth-child(2)").all_inner_texts())
    check("S07f Evidence tab: tool trace lists >=4 distinct tools", len(distinct) >= 4, distinct)
    shot(page, "tab_evidence_and_tool_trace", full=True)
    go(page, "secPolicy")
    check("S07g Policy tab: retrieved chunks with scores shown", page.locator("#chunks .box").count() >= 1 and "score" in page.inner_text("#chunks"), page.locator("#chunks .box").count())
    shot(page, "tab_policy_chunks", full=True)

    # S08 other mode on Analysis tab
    go(page, "secAnalysis")
    other_btn, other_label = ("#btnLlm", "LLM") if mode == "rules" else ("#btnRules", "RULES")
    page.click(other_btn)
    page.wait_for_function("()=>!document.getElementById('btnRules').classList.contains('loading') && !document.getElementById('btnLlm').classList.contains('loading')", timeout=150000)
    page.wait_for_timeout(500)
    tags2 = page.locator("#recBox .tag").all_inner_texts()
    fb2 = page.locator("#recBox .banner").count() > 0
    if mode == "rules":
        check("S08 failure path: LLM analysis without a model key falls back to MANUAL_REVIEW", other_label in tags2 and "\u2192 MANUAL_REVIEW" in tags2 and fb2, tags2)
    else:
        check("S08 rules mode analysis works alongside LLM mode", other_label in tags2 and "\u2192 FRAUD_INVESTIGATION" in tags2, tags2)
    shot(page, f"second_analysis_{other_label}", full=True)
    if mode == "rules":
        page.click("#btnRules")
        page.wait_for_function("()=>document.querySelector('#recBox .tag')&&document.querySelector('#recBox .tag').textContent==='RULES'", timeout=60000)

    # S09 chat tab
    go(page, "secChat")
    page.fill("#q", "Why was this route recommended?")
    page.click("#btnChat")
    page.wait_for_selector("#chatLog .msg.a", timeout=120000)
    ans = page.inner_text("#chatLog .msg.a")
    if mode == "rules":
        check("S09 chat in rules mode returns deterministic summary (no model)", "no model used" in ans, ans[:120])
    else:
        check("S09 chat answered by the model", len(ans) > 20 and "no model used" not in ans, ans[:200])
        print("CHAT_ANSWER", ans[:300].replace("\n", " "), flush=True)
    shot(page, "tab_case_chat")

    # S10 review tab
    go(page, "secReview")
    page.select_option("#disp", "MODIFIED")
    page.fill("#reason", "Need authentication evidence first")
    page.click("#btnReview")
    page.wait_for_timeout(500)
    check("S10a MODIFIED without final route is rejected in the UI", badge(page) == "READY_FOR_REVIEW" and page.locator("#toast div.bad").count() >= 1, badge(page))
    shot(page, "tab_review_validation")
    page.select_option("#route", "MANUAL_REVIEW")
    page.click("#btnReview")
    wait_state(page, "RESOLVED", 30000)
    check("S10b disposition recorded -> RESOLVED with all 5 steps", steps(page) == ["New", "Enriching", "Ready for review", "Under review", "Resolved"], steps(page))
    check("S10c review record shows MODIFIED -> MANUAL_REVIEW", "MODIFIED" in page.inner_text("#reviews") and "MANUAL_REVIEW" in page.inner_text("#reviews"))
    go(page, "secAnalysis")
    check("S10d analyse buttons disabled after resolution", page.is_disabled("#btnRules") and page.is_disabled("#btnLlm"))
    go(page, "secReview")
    check("S10e Reopen enabled, Record disabled", not page.is_disabled("#btnReopen") and page.is_disabled("#btnReview"))
    shot(page, "tab_review_resolved")

    # S11 audit tab
    go(page, "secAudit")
    events = page.locator("#audit div b").all_inner_texts()
    types = [e.split(" ", 1)[1] for e in events]
    check("S11 Audit tab: CASE_CREATED, PLAN_CREATED, TOOL_CALLED, RECOMMENDATION_CREATED, REVIEW_RECORDED present",
          all(t in types for t in ["CASE_CREATED", "PLAN_CREATED", "TOOL_CALLED", "RECOMMENDATION_CREATED", "REVIEW_RECORDED"]), f"{len(types)} events")
    ids = [int(e.split(" ")[0].split("-")[1]) for e in events]
    check("S11b audit event ids strictly increasing (append-only)", ids == sorted(ids) and len(set(ids)) == len(ids))
    shot(page, "tab_audit_trail")

    # S12 reopen
    go(page, "secReview")
    page.fill("#reason", "New evidence received")
    page.click("#btnReopen")
    wait_state(page, "ENRICHING", 20000)
    check("S12 reopen (audited) -> ENRICHING; steps shrink to New, Enriching; Analysis tab re-enabled for analysis",
          steps(page) == ["New", "Enriching"] and not page.is_disabled("#tab_secAnalysis"), steps(page))
    shot(page, "reopened_ENRICHING")

    # S13 open by id from a fresh page: tabs unlock per state
    page.reload()
    check("S13a fresh page again locks tabs", tabs_enabled(page) == ["intake"])
    page.fill("#lookupId", case_id)
    page.click("text=Open")
    page.wait_for_function("()=>document.getElementById('stateBadge').textContent.trim()!==''", timeout=20000)
    check("S13 open existing case by ID restores state, unlocks tabs, lands on Analysis", badge(page) == "ENRICHING" and tabs_enabled(page) == TABS and active_tab(page) == "secAnalysis", tabs_enabled(page))
    go(page, "secPolicy")
    page.fill("#pq", "chocolate cake recipe")
    page.click("#secPolicy button:has-text(\"Search\")")
    page.wait_for_selector("#pres .banner", timeout=10000)
    check("S13b policy search abstains on irrelevant query", "No chunk above threshold" in page.inner_text("#pres"))
    page.fill("#pq", "unrecognised card-not-present transaction")
    page.click("#secPolicy button:has-text(\"Search\")")
    page.wait_for_selector("#pres .box", timeout=10000)
    check("S13c policy search returns cited chunks with scores", "score" in page.inner_text("#pres"), page.inner_text("#pres")[:100])
    shot(page, "tab_policy_search", full=True)

    # S14 starting a brand-new case re-locks the recommendation tabs
    go(page, "intake")
    page.click("text=Load sample")
    page.click("#btnCreate")
    page.wait_for_function("()=>document.getElementById('stateBadge').textContent.trim()==='NEW'", timeout=20000)
    check("S14 creating a new case re-locks Evidence/Policy/Chat/Review until analysed", tabs_enabled(page) == ["intake", "secAnalysis", "secAudit"], tabs_enabled(page))
    shot(page, "new_case_tabs_relocked")

    check("S15 no JavaScript console errors / failed requests", len(console_errors) == 0, console_errors[:3])
    browser.close()

passed = sum(r["result"] == "PASS" for r in results)
json.dump({"mode": mode, "caseId": case_id, "passed": passed, "total": len(results), "results": results}, open(f"{out}/results.json", "w"), indent=1)
print(f"\n{mode}: {passed}/{len(results)} passed")
