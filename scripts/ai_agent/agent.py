"""InternMeet AI test ajani (yerel LLM: Ollama).

Komutlar:
  run      Calisan uygulamayi test eder:
             1. README'deki is kurallarindan LLM ile test senaryolari uretir
             2. Senaryolari uygulamanin API'sinde calistirir; sonuclari kurallari bilen oracle ile denetler
             3. LLM ile beklenmedik/bozuk girdiler uretip API'ye gonderir (5xx arar)
             4. Mevcut test envanterini LLM'e inceletip eksik test senaryolarini bulur
             5. Sorun varsa uygulama loglarini LLM'e inceletip olasi nedeni yazar
             6. Markdown/JSON rapor uretir. Kural ihlali veya sunucu hatasi varsa cikis kodu 1'dir.
  analyze  Pipeline'in onceki bir asamasi basarisiz oldugunda test raporlarini ve son commit'i
           LLM'e inceletip olasi nedeni raporlar.

Ornek (lokal): python scripts/ai_agent/agent.py run --base-url http://localhost:8080
"""
import argparse
import glob
import json
import os
import re
import subprocess
import sys
import time
import uuid
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from executor import ACTIONS, Api, Scenario, repair  # noqa: E402
from llm import LlmError, Ollama  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
ERROR_CODES = ["OK", "INVALID_INPUT", "EMAIL_ALREADY_EXISTS", "COMPANY_PROFILE_EXISTS", "NOT_FOUND", "ACCESS_DENIED",
               "UNAUTHORIZED", "ROLE_NOT_ALLOWED_AT_REGISTRATION", "ROLE_CHANGE_FORBIDDEN", "COMPANY_NOT_APPROVED",
               "QUOTA_FULL", "DUPLICATE_APPLICATION", "CV_INCOMPLETE", "DEADLINE_PASSED", "LISTING_NOT_OPEN",
               "INVALID_STATUS_TRANSITION", "NOT_LISTING_OWNER"]

SYSTEM = ("You are a senior QA test agent for InternMeet, an internship platform with a REST API. "
          "You think about business rules, edge cases and abuse attempts. Answer only with JSON. "
          "Write human-readable texts (names, reasons, suggestions) in Turkish.")

STEP_SCHEMA = {
    "type": "object",
    "properties": {
        "action": {"type": "string", "enum": list(ACTIONS)},
        "user": {"type": "string"}, "target": {"type": "string"}, "role": {"type": "string"},
        "listing": {"type": "string"}, "status": {"type": "string"}, "quota": {"type": "integer"},
        "deadline_days": {"type": "integer"}, "complete": {"type": "boolean"},
        "expect": {"type": "string", "enum": ERROR_CODES},
    },
    "required": ["action", "expect"],
}
SCENARIO_SCHEMA = {
    "type": "object",
    "properties": {"scenarios": {"type": "array", "items": {
        "type": "object",
        "properties": {"name": {"type": "string"}, "rule": {"type": "integer"},
                       "steps": {"type": "array", "items": STEP_SCHEMA}},
        "required": ["name", "rule", "steps"]}}},
    "required": ["scenarios"],
}

EXAMPLE = {"name": "Ayni ilana ikinci basvuru reddedilir", "rule": 4, "steps": [
    {"action": "register", "user": "ali", "role": "STUDENT", "expect": "OK"},
    {"action": "register", "user": "acme", "role": "COMPANY", "expect": "OK"},
    {"action": "create_company", "user": "acme", "expect": "OK"},
    {"action": "approve_company", "user": "kariyer", "target": "acme", "expect": "OK"},
    {"action": "create_listing", "user": "acme", "listing": "ilan1", "quota": 2, "deadline_days": 30, "expect": "OK"},
    {"action": "publish_listing", "user": "acme", "listing": "ilan1", "expect": "OK"},
    {"action": "save_cv", "user": "ali", "complete": True, "expect": "OK"},
    {"action": "apply", "user": "ali", "listing": "ilan1", "expect": "OK"},
    {"action": "apply", "user": "ali", "listing": "ilan1", "expect": "DUPLICATE_APPLICATION"},
]}


def load_rules() -> dict:
    """README §3.2'deki numarali is kurallarini okur (gereksinimlerin tek kaynagi README'dir)."""
    text = (ROOT / "README.md").read_text(encoding="utf-8")
    section = text.split("Testlerde kullanılacak temel iş kuralları", 1)[1].split("---", 1)[0]
    return {int(n): rule.strip() for n, rule in re.findall(r"^(\d)\.\s+(.+)$", section, re.MULTILINE)}


def test_inventory() -> list:
    """Projedeki mevcut testlerin listesi: sinif + test adi (DisplayName varsa o)."""
    items = []
    for path in sorted((ROOT / "src" / "test" / "java").rglob("*.java")):
        name = path.stem
        if not re.search(r"(Test|IT|E2E)$", name):
            continue
        src = path.read_text(encoding="utf-8")
        # Yalnizca @Test / @ParameterizedTest metotlari; DisplayName varsa o kullanilir.
        for m in re.finditer(r"((?:\s*@\w+(?:\((?:[^()]|\([^()]*\))*\))?)+)\s*(?:public\s+)?void\s+(\w+)\s*\(", src):
            annotations, method = m.group(1), m.group(2)
            if not re.search(r"@(Test|ParameterizedTest)\b", annotations):
                continue
            display = re.search(r'@DisplayName\("([^"]+)"\)', annotations)
            items.append(f"{name}: {display.group(1) if display else method}")
    return items


# --------------------------------------------------------------------------------------- run


def generate_scenarios(llm: Ollama, rules: dict, per_rule: int, log) -> list:
    scenarios = []
    vocabulary = "\n".join(f"- {a}: {d}" for a, d in ACTIONS.items())
    rules_text = "\n".join(f"{n}. {r}" for n, r in rules.items())
    for number, rule in rules.items():
        prompt = f"""Business rules of the system (Turkish):
{rules_text}

You write keyword-driven API test scenarios. Available actions:
{vocabulary}

Conventions:
- 'user' is always the one who performs the action. Pre-existing accounts: 'kariyer' (CAREER_CENTER) and 'admin' (ADMIN).
- Every other user must be registered first in the same scenario (short lowercase names like ali, ayse, acme, beta).
- Before a student can apply: company registered, create_company, approved by kariyer, listing created and published,
  and the student saved a complete CV.
- Application status flow: PENDING -> IN_REVIEW -> INTERVIEW -> ACCEPTED or REJECTED.
- 'expect' is OK when the action must succeed, otherwise the error code: {", ".join(ERROR_CODES[1:])}.

Example scenario:
{json.dumps(EXAMPLE, ensure_ascii=False)}

Write {per_rule} new scenario(s) that test rule {number}: "{rule}".
Each scenario must contain the allowed path AND at least one forbidden attempt that the system must refuse.
Set "rule": {number}. Keep each scenario under 16 steps."""
        try:
            data = llm.json(SYSTEM, prompt, SCENARIO_SCHEMA)
        except LlmError as e:
            log(f"  Kural {number}: senaryo uretilemedi ({e})")
            continue
        made = [s for s in data.get("scenarios", []) if isinstance(s, dict) and s.get("steps")][:per_rule]
        for s in made:
            s["rule"] = number
        log(f"  Kural {number}: {len(made)} senaryo, {sum(len(s['steps']) for s in made)} adim")
        scenarios.extend(made)
    return scenarios


def run_scenarios(api: Api, scenarios: list, fixed: dict, db_exec, career_email: str, log) -> list:
    results = []
    run_id = uuid.uuid4().hex[:6]
    for i, scenario in enumerate(scenarios, 1):
        world = Scenario(api, f"s{i}{run_id}", fixed, db_exec)
        scenario["steps"], scenario["repaired"] = repair(scenario["steps"])
        steps = [world.run(j, step) for j, step in enumerate(scenario["steps"], 1)]
        invariants = world.check_invariants(career_email)
        counts = {k: sum(1 for s in steps if s.outcome == k)
                  for k in ("ok", "mismatch", "violation", "server_error", "invalid")}
        log(f"  [{i:02d}] Kural {scenario['rule']} | {scenario.get('name', '')[:60]} | onarilan={scenario['repaired']} " +
            ", ".join(f"{k}={v}" for k, v in counts.items() if v) + (" | DEGISMEZ IHLALI" if invariants else ""))
        results.append({"scenario": scenario, "steps": steps, "invariants": invariants, "counts": counts})
    return results


def triage_mismatches(llm: Ollama, rules: dict, results: list, limit: int) -> list:
    """LLM beklentisi ile uygulamanin davranisi uyusmayan adimlari LLM'e yorumlatir (pipeline'i durdurmaz)."""
    triaged = []
    for res in results:
        for step in res["steps"]:
            if step.outcome != "mismatch" or len(triaged) >= limit:
                continue
            rule_no = res["scenario"]["rule"]
            previous = [s.step for s in res["steps"] if s.index < step.index][-6:]
            prompt = f"""Rule {rule_no}: "{rules.get(rule_no, '')}"
All rules: {json.dumps(rules, ensure_ascii=False)}
Previous steps: {json.dumps(previous, ensure_ascii=False)}
Step: {json.dumps(step.step, ensure_ascii=False)}
Test expected: {step.step.get('expect')} ; application answered HTTP {step.http_status} code {step.code}
Body: {step.body[:200]}

Is the application wrong (APP_BUG) or was the test expectation wrong (TEST_ERROR)?
Answer JSON: {{"verdict": "APP_BUG" or "TEST_ERROR", "reason": "<Turkish, one sentence>"}}"""
            try:
                data = llm.json(SYSTEM, prompt)
            except LlmError as e:
                data = {"verdict": "?", "reason": str(e)}
            triaged.append({"scenario": res["scenario"].get("name"), "rule": rule_no, "step": step.step,
                            "actual": step.code, "verdict": data.get("verdict"), "reason": data.get("reason")})
    return triaged


def fuzz(llm: Ollama, api: Api, fixed: dict, career_email: str, log) -> list:
    """LLM'e bozuk/sinir degerli istekler urettirir; uygulamanin 5xx vermeden reddetmesi beklenir."""
    world = Scenario(api, "fz" + uuid.uuid4().hex[:6], fixed, None)
    setup = [
        {"action": "register", "user": "ogr", "role": "STUDENT"},
        {"action": "register", "user": "firma", "role": "COMPANY"},
        {"action": "create_company", "user": "firma"},
        {"action": "approve_company", "user": "kariyer", "target": "firma"},
        {"action": "create_listing", "user": "firma", "listing": "ilan", "quota": 1, "deadline_days": 30},
        {"action": "publish_listing", "user": "firma", "listing": "ilan"},
    ]
    for i, s in enumerate(setup, 1):
        world.run(i, dict(s, expect="OK"))
    if "ilan" not in world.listings:
        log("  Fuzz hazirligi basarisiz, atlandi")
        return []
    endpoints = {
        "register": ("POST", "/api/auth/register", None,
                     '{"email":"x@y.z","fullName":"Ad","password":"sifre1234","role":"STUDENT"}'),
        "listing": ("POST", "/api/company/listings", "firma",
                    '{"title":"T","description":"D","city":"Izmir","quota":1,"deadline":"2030-01-01"}'),
        "cv": ("PUT", "/api/student/cv", "ogr",
               '{"fullName":"A","email":"a@b.c","phone":"1","university":"U","department":"D",'
               '"graduationYear":2027,"skills":["Java"]}'),
        "apply": ("POST", "/api/student/applications", "ogr", '{"listingId":1}'),
    }
    prompt = ("Generate 10 adversarial HTTP request bodies to test input validation of these JSON endpoints:\n" +
              "\n".join(f"- {k}: valid example {v[3]}" for k, v in endpoints.items()) +
              "\nUse wrong types, missing fields, huge numbers, negative numbers, very long strings, unicode, "
              "SQL/HTML injection text, malformed JSON, null values, arrays instead of objects. "
              'Answer JSON: {"cases":[{"endpoint":"register|listing|cv|apply","description":"<Turkish>",'
              '"body":"<the raw request body as a string>"}]}')
    try:
        cases = llm.json(SYSTEM, prompt).get("cases", [])
    except LlmError as e:
        log(f"  Fuzz senaryolari uretilemedi: {e}")
        return []
    results = []
    for case in cases[:12]:
        if not isinstance(case, dict) or case.get("endpoint") not in endpoints:
            continue
        method, path, who, _ = endpoints[case["endpoint"]]
        body = case.get("body")
        raw = body if isinstance(body, str) else json.dumps(body, ensure_ascii=False)
        email = world.users[who]["email"] if who else None
        status, _, text = api.call(method, path, email, raw=raw)
        results.append({"endpoint": case["endpoint"], "description": case.get("description", ""),
                        "body": raw[:120], "status": status, "server_error": status >= 500})
    log(f"  {len(results)} bozuk istek gonderildi, {sum(r['server_error'] for r in results)} sunucu hatasi")
    return results


def coverage_gaps(llm: Ollama, rules: dict, log) -> list:
    inventory = test_inventory()
    prompt = f"""Business rules:
{json.dumps(rules, ensure_ascii=False, indent=0)}

Existing automated tests ({len(inventory)}), format "TestClass: test name":
{chr(10).join(inventory)}

For each rule, find important edge cases or abuse scenarios that are NOT covered by the existing tests.
Only list genuinely missing cases (max 2 per rule). Answer JSON:
{{"gaps":[{{"rule": <number>, "missing_case": "<Turkish>", "why": "<Turkish, short>"}}]}}"""
    try:
        gaps = llm.json(SYSTEM, prompt).get("gaps", [])
    except LlmError as e:
        log(f"  Eksik test analizi yapilamadi: {e}")
        return []
    gaps = [g for g in gaps if isinstance(g, dict) and g.get("missing_case")]
    log(f"  {len(inventory)} mevcut test incelendi, {len(gaps)} eksik senaryo onerildi")
    return gaps


def analyze_logs(llm: Ollama, problems: list, logs_cmd: str | None) -> dict | None:
    if not problems:
        return None
    logs = ""
    if logs_cmd:
        done = subprocess.run(logs_cmd, shell=True, capture_output=True, text=True, encoding="utf-8",
                              errors="replace")
        logs = "\n".join(line for line in done.stdout.splitlines()
                         if re.search(r"ERROR|WARN|Exception|Caused by|\tat com\.internmeet", line))[-6000:]
    prompt = f"""The AI test agent found these problems in the running application:
{json.dumps(problems[:15], ensure_ascii=False, indent=1)}

Relevant application log lines:
{logs or "(no logs)"}

Explain the most probable root cause and where in the code to look.
Answer JSON: {{"probable_cause": "<Turkish>", "where_to_look": "<Turkish>", "suggestion": "<Turkish>"}}"""
    try:
        return llm.json(SYSTEM, prompt)
    except LlmError as e:
        return {"probable_cause": f"Analiz yapilamadi: {e}"}


def cmd_run(args) -> int:
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    lines = []

    def log(msg):
        print(msg, flush=True)
        lines.append(msg)

    llm = Ollama(args.ollama_url, args.model)
    llm.ensure_model()
    api = Api(args.base_url)
    career = os.environ.get("BOOTSTRAP_CAREER_CENTER_EMAIL", "kariyer@internmeet.local")
    admin = os.environ.get("BOOTSTRAP_ADMIN_EMAIL", "admin@internmeet.local")
    Api.passwords = {career: os.environ.get("BOOTSTRAP_CAREER_CENTER_PASSWORD", ""),
                     admin: os.environ.get("BOOTSTRAP_ADMIN_PASSWORD", "")}
    fixed = {"kariyer": {"email": career, "role": "CAREER_CENTER", "id": None},
             "admin": {"email": admin, "role": "ADMIN", "id": None}}
    db_exec = args.db_exec.split() if args.db_exec else None
    started = time.time()

    rules = load_rules()
    log(f"== 1. Gereksinimlerden senaryo uretimi ({len(rules)} kural, model {args.model})")
    scenarios = generate_scenarios(llm, rules, args.per_rule, log)
    log("== 2. Senaryolarin uygulamada calistirilmasi")
    results = run_scenarios(api, scenarios, fixed, db_exec, career, log)
    (out / "scenarios.json").write_text(json.dumps(scenarios, ensure_ascii=False, indent=2), encoding="utf-8")

    log("== 3. Uyumsuzluklarin LLM ile degerlendirilmesi")
    triaged = triage_mismatches(llm, rules, results, args.triage_limit)
    log(f"  {len(triaged)} uyumsuzluk degerlendirildi")

    log("== 4. Bozuk ve beklenmedik girdiler (fuzz)")
    fuzz_results = fuzz(llm, api, fixed, career, log)

    log("== 5. Mevcut testlerdeki eksikler")
    gaps = coverage_gaps(llm, rules, log)

    problems = []
    for res in results:
        for s in res["steps"]:
            if s.outcome in ("violation", "server_error"):
                problems.append({"scenario": res["scenario"].get("name"), "rule": res["scenario"]["rule"],
                                 "step": s.step, "http": s.http_status, "code": s.code, "problem": s.notes})
        for inv in res["invariants"]:
            problems.append({"scenario": res["scenario"].get("name"), "problem": [inv]})
    for f in fuzz_results:
        if f["server_error"]:
            problems.append({"fuzz": f["description"], "body": f["body"], "http": f["status"],
                             "problem": ["Sunucu hatasi (5xx)"]})

    log("== 6. Log analizi")
    diagnosis = analyze_logs(llm, problems, args.logs_cmd)
    log("  Sorun yok, analiz gerekmedi" if diagnosis is None else f"  {diagnosis.get('probable_cause', '')[:200]}")

    executed = sum(1 for r in results if any(s.outcome != "invalid" for s in r["steps"]))
    summary = {
        "model": args.model, "duration_s": round(time.time() - started), "llm_calls": llm.calls,
        "llm_seconds": round(llm.seconds), "scenarios": len(scenarios), "executed_scenarios": executed,
        "steps": sum(len(r["steps"]) for r in results),
        "repaired_steps": sum(r["scenario"].get("repaired", 0) for r in results),
        "outcomes": {k: sum(r["counts"][k] for r in results)
                     for k in ("ok", "mismatch", "violation", "server_error", "invalid")},
        "invariant_violations": sum(len(r["invariants"]) for r in results),
        "fuzz_cases": len(fuzz_results), "fuzz_server_errors": sum(f["server_error"] for f in fuzz_results),
        "problems": len(problems),
    }
    failed = bool(problems) or executed == 0
    report = render_report(summary, results, triaged, fuzz_results, gaps, problems, diagnosis, failed)
    (out / "report.md").write_text(report, encoding="utf-8")
    (out / "report.json").write_text(json.dumps({
        "summary": summary, "problems": problems, "diagnosis": diagnosis, "triage": triaged, "gaps": gaps,
        "fuzz": fuzz_results}, ensure_ascii=False, indent=2), encoding="utf-8")
    (out / "agent.log").write_text("\n".join(lines), encoding="utf-8")
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as fh:
            fh.write(report + "\n")
    if executed == 0:
        log("HATA: ajan calistirilabilir hicbir senaryo uretemedi")
    log(f"== Sonuc: {'BASARISIZ' if failed else 'BASARILI'} ({len(problems)} sorun) -> {out / 'report.md'}")
    return 1 if failed else 0


def md(text) -> str:
    return str(text).replace("|", "\\|").replace("\n", " ")


def render_report(summary, results, triaged, fuzz_results, gaps, problems, diagnosis, failed) -> str:
    o = summary["outcomes"]
    r = [f"## {'❌' if failed else '✅'} AI Agent Test raporu", "",
         f"Model: `{summary['model']}` (Ollama, yerel) · Süre: {summary['duration_s']} sn · "
         f"LLM çağrısı: {summary['llm_calls']}", "",
         "| Ölçüt | Değer |", "|---|---|",
         f"| LLM'in gereksinimlerden ürettiği senaryo | {summary['scenarios']} ({summary['steps']} adım) |",
         f"| Beklendiği gibi sonuçlanan adım | {o['ok']} |",
         f"| **Kural ihlali (oracle)** | {o['violation'] + summary['invariant_violations']} |",
         f"| **Sunucu hatası (5xx)** | {o['server_error'] + summary['fuzz_server_errors']} |",
         f"| LLM beklentisiyle uyuşmayan adım (bilgi) | {o['mismatch']} |",
         f"| Ajanın tamamladığı eksik adım (rol / kayıt) | {summary['repaired_steps']} |",
         f"| Geçersiz senaryo adımı (LLM hatası, atlandı) | {o['invalid']} |",
         f"| Bozuk/beklenmedik girdi denemesi | {summary['fuzz_cases']} |", ""]
    if problems:
        r += ["### ❌ Bulunan sorunlar", ""]
        r += [f"- {md(p.get('scenario') or p.get('fuzz'))}: {md('; '.join(p['problem']))}"
              + (f" (`{md(json.dumps(p['step'], ensure_ascii=False))}` → HTTP {p.get('http')})" if p.get("step") else "")
              for p in problems[:20]]
        r.append("")
    if diagnosis:
        r += ["### 🔎 Log analizi (olası neden)", "",
              f"- **Olası neden:** {md(diagnosis.get('probable_cause', ''))}",
              f"- **Bakılacak yer:** {md(diagnosis.get('where_to_look', ''))}",
              f"- **Öneri:** {md(diagnosis.get('suggestion', ''))}", ""]
    r += ["### Senaryolar", "", "| Kural | Senaryo | Adım | Sonuç |", "|---|---|---|---|"]
    for res in results:
        c = res["counts"]
        status = "❌" if (c["violation"] or c["server_error"] or res["invariants"]) else (
            "⚠️" if c["mismatch"] else ("➖" if c["ok"] == 0 else "✅"))
        r.append(f"| {res['scenario']['rule']} | {md(res['scenario'].get('name', ''))} | {len(res['steps'])} | "
                 f"{status} {c['ok']} uygun" + (f", {c['mismatch']} uyumsuz" if c["mismatch"] else "") +
                 (f", {c['invalid']} geçersiz" if c["invalid"] else "") + " |")
    if triaged:
        r += ["", "### LLM beklentisi tutmayan adımların değerlendirmesi", "",
              "| Kural | Adım | Gelen | LLM kararı | Gerekçe |", "|---|---|---|---|---|"]
        r += [f"| {t['rule']} | `{md(t['step'].get('action'))}` beklenen {md(t['step'].get('expect'))} | "
              f"{md(t['actual'])} | {md(t['verdict'])} | {md(t['reason'])} |" for t in triaged]
    if fuzz_results:
        r += ["", "### Bozuk girdi denemeleri", "", "| Uç | Deneme | HTTP |", "|---|---|---|"]
        r += [f"| {f['endpoint']} | {md(f['description'])} | {'❌ ' if f['server_error'] else ''}{f['status']} |"
              for f in fuzz_results]
    if gaps:
        r += ["", "### Mevcut testlerde eksik görülen senaryolar (öneri)", "", "| Kural | Eksik senaryo | Neden |",
              "|---|---|---|"]
        r += [f"| {md(g.get('rule'))} | {md(g.get('missing_case'))} | {md(g.get('why', ''))} |" for g in gaps]
    r += ["", "_Karar kuralı: oracle'ın tespit ettiği kural ihlali veya sunucu hatası pipeline'ı durdurur; "
          "LLM'in kendi beklentisiyle uyuşmayan adımlar bilgi amaçlıdır._"]
    return "\n".join(r)


# --------------------------------------------------------------------------------------- analyze


def failing_tests(report_dirs: list) -> list:
    failures = []
    for d in report_dirs:
        for path in glob.glob(os.path.join(d, "**", "TEST-*.xml"), recursive=True):
            try:
                suite = ET.parse(path).getroot()
            except ET.ParseError:
                continue
            for case in suite.iter("testcase"):
                problem = case.find("failure")
                if problem is None:
                    problem = case.find("error")
                if problem is not None:
                    trace = "\n".join((problem.text or "").splitlines()[:8])
                    failures.append({"test": f"{case.get('classname', '').rsplit('.', 1)[-1]}.{case.get('name')}",
                                     "message": (problem.get("message") or "")[:400], "trace": trace[:800]})
    return failures


def cmd_analyze(args) -> int:
    llm = Ollama(args.ollama_url, args.model)
    llm.ensure_model()
    failures = failing_tests(args.reports)
    diff = subprocess.run(["git", "show", "--stat", "--patch", "--format=%s", "HEAD"], cwd=ROOT,
                          capture_output=True, text=True, encoding="utf-8", errors="replace").stdout[:6000]
    prompt = f"""A CI pipeline stage failed: {args.stage}.
Failing tests ({len(failures)}):
{json.dumps(failures[:12], ensure_ascii=False, indent=1)}

Last commit (message, changed files, diff):
{diff}

Business rules: {json.dumps(load_rules(), ensure_ascii=False)}

Find the most probable root cause. Answer JSON:
{{"summary": "<Turkish>", "probable_cause": "<Turkish>", "suspected_change": "<file and line/change>",
  "violated_rule": "<rule number or ->", "suggestion": "<Turkish>"}}"""
    try:
        result = llm.json(SYSTEM, prompt)
    except LlmError as e:
        result = {"summary": f"Analiz yapilamadi: {e}"}
    lines = [f"## 🔎 AI hata analizi: {args.stage} başarısız", "",
             f"Model: `{args.model}` (Ollama, yerel) · Başarısız test: {len(failures)}", "",
             f"- **Özet:** {md(result.get('summary', ''))}",
             f"- **Olası neden:** {md(result.get('probable_cause', ''))}",
             f"- **Şüpheli değişiklik:** {md(result.get('suspected_change', ''))}",
             f"- **İlgili iş kuralı:** {md(result.get('violated_rule', ''))}",
             f"- **Öneri:** {md(result.get('suggestion', ''))}", "", "<details><summary>Başarısız testler</summary>", ""]
    lines += [f"- `{f['test']}`: {md(f['message'][:200])}" for f in failures[:20]]
    lines += ["", "</details>"]
    report = "\n".join(lines)
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    (out / "failure-analysis.md").write_text(report, encoding="utf-8")
    print(report)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as fh:
            fh.write(report + "\n")
    return 0


def main() -> int:
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description="InternMeet AI test ajani")
    parser.add_argument("--ollama-url", default=os.environ.get("OLLAMA_URL", "http://localhost:11434"))
    parser.add_argument("--model", default=os.environ.get("AI_MODEL", "qwen2.5:3b"))
    parser.add_argument("--out", default="target/ai-agent")
    sub = parser.add_subparsers(dest="command", required=True)
    run = sub.add_parser("run", help="calisan uygulamayi test et")
    run.add_argument("--base-url", default="http://localhost:8080")
    run.add_argument("--per-rule", type=int, default=int(os.environ.get("AI_SCENARIOS_PER_RULE", "1")))
    run.add_argument("--triage-limit", type=int, default=8)
    run.add_argument("--db-exec", default=os.environ.get("AI_AGENT_DB_EXEC"),
                     help="SQL calistirma komutu (expire_listing icin), orn. 'docker compose ... psql -c'")
    run.add_argument("--logs-cmd", default=os.environ.get("AI_AGENT_LOGS_CMD"),
                     help="uygulama loglarini yazdiran komut")
    analyze = sub.add_parser("analyze", help="basarisiz pipeline asamasini analiz et")
    analyze.add_argument("--stage", required=True)
    analyze.add_argument("--reports", nargs="+", default=["reports"])
    args = parser.parse_args()
    return cmd_run(args) if args.command == "run" else cmd_analyze(args)


if __name__ == "__main__":
    sys.exit(main())
