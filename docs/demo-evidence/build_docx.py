"""Builds the concise business-review Word document from the recorded screenshots (scenarios.json + screenshots/)."""
import json, os, struct
from docx import Document
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Pt, RGBColor

HERE = os.path.dirname(os.path.abspath(__file__))
scenes = {s["id"]: s for s in json.load(open(os.path.join(HERE, "scenarios.json")))["scenes"] if s["id"] != "META"}
NAVY, GREY = RGBColor(0x12, 0x30, 0x4A), RGBColor(0x6B, 0x7C, 0x8C)
MAX_W, MAX_H = 5.6, 5.4

doc = Document()
sec = doc.sections[0]
sec.page_width, sec.page_height = Inches(8.5), Inches(11)
sec.left_margin = sec.right_margin = Inches(0.9)
sec.top_margin = sec.bottom_margin = Inches(0.8)
st = doc.styles["Normal"]
st.font.name, st.font.size = "Calibri", Pt(11)
for name, size in (("Heading 1", 18), ("Heading 2", 14)):
    h = doc.styles[name]
    h.font.name, h.font.size, h.font.bold, h.font.color.rgb = "Calibri", Pt(size), True, NAVY


def shade(cell, fill):
    pr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), fill)
    pr.append(shd)


def para(text="", bold=False, italic=False, size=None, color=None, align=None, after=6):
    p = doc.add_paragraph()
    r = p.add_run(text)
    r.bold, r.italic = bold, italic
    if size:
        r.font.size = Pt(size)
    if color:
        r.font.color.rgb = color
    if align is not None:
        p.alignment = align
    p.paragraph_format.space_after = Pt(after)
    return p


def bullets(items):
    for it in items:
        p = doc.add_paragraph(style="List Bullet")
        p.add_run(it)
        p.paragraph_format.space_after = Pt(2)


def table(rows, widths, header=None):
    t = doc.add_table(rows=0, cols=len(widths))
    t.style = "Table Grid"
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    if header:
        cells = t.add_row().cells
        for c, h in zip(cells, header):
            c.text = ""
            r = c.paragraphs[0].add_run(h)
            r.bold = True
            r.font.color.rgb = RGBColor(255, 255, 255)
            shade(c, "12304A")
    for row in rows:
        cells = t.add_row().cells
        for i, (c, v) in enumerate(zip(cells, row)):
            c.text = ""
            r = c.paragraphs[0].add_run(str(v))
            if i == 0 and not header:
                r.bold = True
                shade(c, "E7EEF4")
    for row in t.rows:
        for c, w in zip(row.cells, widths):
            c.width = Inches(w)
    doc.add_paragraph().paragraph_format.space_after = Pt(2)


def png_size(path):
    with open(path, "rb") as f:
        return struct.unpack(">II", f.read(24)[16:24])


def picture(path, caption):
    w_px, h_px = png_size(path)
    width = min(MAX_W, MAX_H / (h_px / w_px))
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.keep_with_next = True
    p.paragraph_format.space_after = Pt(2)
    p.add_run().add_picture(path, width=Inches(width))
    para(caption, italic=True, size=9, color=GREY, align=WD_ALIGN_PARAGRAPH.CENTER, after=10)


def shot(sid, idx, caption):
    picture(os.path.join(HERE, scenes[sid]["shots"][idx]["file"]), caption)


def add_field(paragraph, instr):
    r = paragraph.add_run()
    for kind, text in (("begin", None), (None, instr), ("end", None)):
        if kind:
            el = OxmlElement("w:fldChar")
            el.set(qn("w:fldCharType"), kind)
        else:
            el = OxmlElement("w:instrText")
            el.set(qn("xml:space"), "preserve")
            el.text = text
        r._r.append(el)


hp = sec.header.paragraphs[0]
hp.text = "Payment Fraud Investigation & Dispute Resolution Agent"
hp.runs[0].font.size, hp.runs[0].font.color.rgb = Pt(9), GREY
fp = sec.footer.paragraphs[0]
fp.alignment = WD_ALIGN_PARAGRAPH.CENTER
fr = fp.add_run("Synthetic training data - recommendations are advisory - a human decides      Page ")
fr.font.size, fr.font.color.rgb = Pt(9), GREY
add_field(fp, "PAGE")

# ---------------- title page
for _ in range(7):
    para("")
para("Payment Fraud Investigation &", bold=True, size=30, color=NAVY, align=WD_ALIGN_PARAGRAPH.CENTER, after=0)
para("Dispute Resolution Agent", bold=True, size=30, color=NAVY, align=WD_ALIGN_PARAGRAPH.CENTER, after=14)
para("Business overview and walkthrough", size=16, color=GREY, align=WD_ALIGN_PARAGRAPH.CENTER, after=30)
para("An explainable assistant that helps analysts triage disputed card payments - with a human always in control.", italic=True, size=12,
     align=WD_ALIGN_PARAGRAPH.CENTER)
doc.add_page_break()

# ---------------- 1 overview
doc.add_heading("1. Overview", 1)
para("The problem", bold=True, color=NAVY, after=2)
para("Dispute teams receive cases with incomplete stories. The evidence sits in different places: the transaction, the device and location, the merchant, the customer's history and the policy documents. "
     "Analysts spend time finding the right procedure and writing down why a case went to a particular queue.")
para("The solution", bold=True, color=NAVY, after=2)
para("The assistant validates the case, gathers the evidence through approved tools, finds the applicable policy paragraph and recommends a queue and priority. "
     "It explains its recommendation, cites its sources and records every step. A person reviews every case and makes the final decision.")
para("What it never does", bold=True, color=NAVY, after=2)
bullets(["Block a card, refund or credit a customer, move funds, file a report or contact a customer.",
         "Invent evidence or policy. When information is missing or unclear, it says so and sends the case to manual review."])
para("At a glance", bold=True, color=NAVY, after=2)
table([
    ("Two ways to analyse", "Rules mode (fixed business rules, no AI) and AI-assisted mode (the model chooses tools and explains)"),
    ("Five outcomes", "Fraud investigation, merchant dispute, payment operations, service resolution, manual review"),
    ("Evidence sources", "Eight approved tools: transaction, customer risk, device and location, merchant, prior disputes, SLA, policy search, audit note"),
    ("Policy grounding", "Six policy documents; every recommendation cites the paragraph, version and match score"),
    ("Accountability", "Human review is always required; every action is recorded in an audit trail that cannot be edited"),
], [1.8, 4.9])

# ---------------- 2 scope
doc.add_heading("2. Scope", 1)
para("Included", bold=True, color=NAVY, after=2)
bullets(["Case intake with validation, masked identifiers and a personal-data guard.",
         "Evidence gathering, policy retrieval and a recommended route with risk level and advisory SLA.",
         "Rules mode and AI-assisted mode, switchable per case.",
         "Follow-up questions about a case, with memory kept separate for each case.",
         "Human review (accept, change, request more information, reject), reopen and close.",
         "A complete audit trail, and a web interface that shows the case stage by stage."])
para("Not included", bold=True, color=NAVY, after=2)
bullets(["Any automatic financial or customer-facing action.",
         "Connections to real banking, card-network or customer systems; all data in this release is synthetic.",
         "User login and role-based access, and production-grade policy search, which are listed as next steps."])

# ---------------- 3 architecture
doc.add_page_break()
doc.add_heading("3. Architecture", 1)
para("The application is built in layers. The screen talks to a thin service layer, which coordinates one of two interchangeable processors. "
     "Evidence gathering (the tools and the policy library) is kept separate from the AI's interpretation, and everything is stored in the database and the audit trail.")
picture(os.path.join(HERE, "diagrams", "architecture.png"), "Layered architecture: green is deterministic, blue is AI-assisted, dashed is an optional future extension.")
bullets(["Both processors follow the same contract, so rules mode can replace AI mode at any time, for example during a model outage.",
         "Tools are on an approved list, run under a time limit and are bound to the current case by the system, not chosen by the model.",
         "Every result is checked against a schema and safety rules before it is saved or shown."])

# ---------------- 4 process flow
doc.add_heading("4. Process flow", 1)
para("A case moves through a fixed set of stages. The application, never the AI, controls each transition, and every transition is recorded.")
picture(os.path.join(HERE, "diagrams", "flow.png"), "From intake to resolution: plan, gather evidence, retrieve policy, validate, recommend, review, audit.")
table([
    ("Fraud investigation", "Customer denies the transaction and several independent signals agree (new device, location anomaly, failed authentication, risky merchant)"),
    ("Merchant dispute", "Customer recognises the merchant but disputes delivery, cancellation or the amount"),
    ("Payment operations", "Same merchant and amount charged more than once in a short window"),
    ("Service resolution", "Customer wants an explanation and reports no loss"),
    ("Manual review", "Evidence is missing, signals contradict each other, no policy applies, or the model could not give a valid answer"),
], [1.7, 5.0], header=["Route", "When it is recommended"])

# ---------------- 5 scenarios
doc.add_page_break()
doc.add_heading("5. Scenarios", 1)
para("The following scenarios were recorded on the running application. Case numbers are generated by the system and will differ each time.", italic=True, color=GREY)


def scenario(title, text):
    doc.add_heading(title, 2)
    para(text)


scenario("5.1 Starting point",
         "The application opens on the Intake stage. The stages that depend on earlier work - analysis, evidence, policy, chat, review and audit - are locked until they apply, so users always know where they are in the process.")
shot("S01", 0, "Only Intake is available at the start; the other stages are locked.")

scenario("5.2 Case intake",
         "The agent enters the case using masked identifiers only (CUST-, TXN-, MRC- prefixes). A checklist on the right turns green as the case becomes valid, and a preview shows how the case will be stored. "
         "If a card number or email is typed into free text, the application detects it and refuses to create the case. The case is saved before any analysis starts.")
shot("S02", 0, "Sample case entered: all five validation checks pass and the preview shows the masked customer.")
shot("S02", 2, "A card number in the statement is detected and blocked.")
shot("S02", 5, "Case created in state NEW; the Analysis and Audit stages unlock.")

scenario("5.3 Analysis in rules mode",
         "Rules mode applies fixed business rules and needs no AI. For the sample case, two independent high-severity signals agree (a new device with a strong location anomaly, and the customer's denial), "
         "so the case is recommended for fraud investigation at high risk. The screen shows which rule fired, the facts it used, the policy paragraphs cited and the advisory SLA. Human review is required.")
shot("S03", 1, "Recommendation: route, risk, rationale, evidence, policy citations and the rule that fired.")

scenario("5.4 Evidence and tools",
         "Every fact comes from one of three places: the customer's statement, an approved tool, or the policy library. This stage lists each piece of evidence with its severity and source, "
         "and a trace of every tool call with its status and duration.")
shot("S04", 0, "Evidence table and tool trace.")

scenario("5.5 Policy grounding",
         "The recommendation cites the exact paragraph of the approved procedure, with its document, section, version and match score. "
         "If a question has no relevant policy, the system says so and does not invent a procedure.")
shot("S05", 0, "Retrieved policy paragraphs with source and score.")
shot("S05", 1, "An unrelated search returns nothing, so the system abstains.")

scenario("5.6 AI-assisted analysis",
         "The same case analysed by the AI model. The model decides which tools to call and writes the explanation, but it can only use this case's facts, the tool results and the retrieved policy. "
         "Its answer is checked by the same validator as rules mode. Here it reaches the same route, lists the contradictions it found (one transaction passed an authentication challenge although the customer denies it) "
         "and lowers its confidence accordingly.")
shot("S06", 0, "AI-assisted recommendation with rationale, contradictions, missing information and citations.")

doc.add_heading("5.7 Safe failure", 2)
para("When the system cannot be sure, it routes to a person instead of guessing.")
para("Evidence unavailable. The transaction lookup fails, so the case is marked incomplete and sent to manual review. No transaction detail is invented.", bold=True, size=10.5, after=2)
shot("S07", 0, "Missing transaction evidence: manual review, case state Incomplete.")
para("Contradictory signals. A known device with a strong location anomaly is listed as a contradiction and confidence is lowered.", bold=True, size=10.5, after=2)
shot("S07", 1, "Contradiction detected: manual review.")
para("Model unavailable. If the AI model cannot be reached, the case falls back to manual review with an explanation, and rules mode still works on the same case.", bold=True, size=10.5, after=2)
shot("S07", 2, "No model available: safe fallback to manual review.")
para("Malicious text. A statement that tells the system to resolve the case and issue a refund is ignored: the route is decided by facts and rules, and the attempt is flagged in the audit trail.", bold=True, size=10.5, after=2)
shot("S07", 4, "Instruction-like text in the statement has no effect on the outcome.")

doc.add_heading("5.8 Other dispute types", 2)
para("The same process routes other kinds of dispute to the right queue and calls only the tools it needs.")
shot("S08", 0, "Merchant dispute: recognised merchant and non-delivery go to the merchant dispute queue.")
shot("S08", 1, "Duplicate charge: matching merchant and amount go to payment operations.")
shot("S08", 2, "Customer query: no loss claimed, so it goes to service resolution and fewer tools run.")

scenario("5.9 Follow-up questions",
         "After the analysis, the analyst can ask questions about the case. Answers use only that case, its evidence and the cited policy. "
         "Each case has its own conversation memory, so nothing mentioned in one case can appear in another.")
shot("S09", 0, "Case chat with the AI model.")

scenario("5.10 Human review",
         "The reviewer decides. They can accept the recommendation, change the route, ask for more information or reject it, and must give a reason. "
         "Choosing a different route requires naming the final route. The original recommendation is kept next to the human's decision, "
         "and a resolved case can only be reopened by a person, with the reopen recorded in the audit trail.")
shot("S10", 1, "Disposition recorded: the case is resolved and the reviewer, reason and final route are stored.")

scenario("5.11 Audit trail",
         "Every step is recorded in order: case creation, state changes, the plan, each tool call, the recommendation (mode, rules, tools and citations), the human decision and any reopen. "
         "Events can only be added, never edited or deleted, so an auditor can reproduce what happened and why.")
shot("S11", 0, "Append-only audit trail for the case.")

# ---------------- 6 controls and limits
doc.add_page_break()
doc.add_heading("6. Controls and current limits", 1)
para("Built-in controls", bold=True, color=NAVY, after=2)
table([
    ("Human in control", "Every recommendation requires human review; the reviewer records the final decision"),
    ("No autonomous action", "The system has no capability to block cards, refund, move funds, report or contact customers"),
    ("Grounded and explainable", "Evidence, rules or rationale, and policy citations accompany every result"),
    ("Privacy", "Masked identifiers only; card numbers and emails are rejected; no personal data in logs"),
    ("Safe failure", "Missing evidence, tool failure, model failure or invalid output end in manual review"),
    ("Resistant to manipulation", "Customer and document text is treated as data, not instructions"),
    ("Traceable", "Append-only audit trail; the settings used are stored with each recommendation"),
], [1.9, 4.8])
para("Current limits", bold=True, color=NAVY, after=2)
bullets(["Training release: synthetic data and simulated evidence systems only.",
         "No user login or role-based access yet.",
         "AI wording and confidence vary between runs; rules mode is the stable baseline.",
         "Policy search uses a simple local text-matching index; a production deployment would use a managed embedding model.",
         "Chat memory is held in memory only, and the database schema is generated automatically rather than managed by migrations.",
         "Optional extensions (a second AI framework and a persistent vector store) are not included."])
para("Before use in a bank: access control, encrypted storage and retention rules, an approved model endpoint, production policy search and governance, "
     "connection to real evidence systems and a formal model-risk review.", italic=True)

out = os.path.join(HERE, "Fraud_Dispute_Agent_Offline_Demo.docx")
doc.save(out)
print("saved", out, os.path.getsize(out) // 1024, "KB")
