"""LLM'in yazdigi anahtar kelime (keyword) senaryolarini calisan uygulamanin REST API'sinde uygular.

Dogruluk karari LLM'e birakilmaz: her adimin sonucu README'deki 8 is kuralini bilen deterministik bir
"oracle" ile kontrol edilir. Ornegin onaysiz sirketin ilan yayinlayabilmesi ya da kontenjanin asilmasi
kural ihlali (violation) sayilir. LLM'in kendi beklentisi ile sonucun uyusmamasi ise "uyumsuzluk" olarak
raporlanir ve LLM'e yorumlatilir.
"""
import base64
import json
import subprocess
import urllib.error
import urllib.request
from dataclasses import dataclass, field
from datetime import date, timedelta

PASSWORD = "AiAgent123!"
NEXT = {"PENDING": {"IN_REVIEW"}, "IN_REVIEW": {"INTERVIEW"}, "INTERVIEW": {"ACCEPTED", "REJECTED"}}
FINAL = {"ACCEPTED", "REJECTED", "WITHDRAWN"}
CV_FIELDS = ["fullName", "email", "phone", "university", "department", "graduationYear", "skills"]

ACTIONS = {
    "register": "user registers with role (STUDENT, COMPANY; ADMIN/CAREER_CENTER must be refused)",
    "create_company": "company user creates its company profile (starts PENDING)",
    "approve_company": "user (normally 'kariyer') approves the company of target",
    "reject_company": "user (normally 'kariyer') rejects the company of target",
    "create_listing": "company user creates draft listing (quota, deadline_days from today)",
    "publish_listing": "company user publishes listing",
    "close_listing": "company user closes listing",
    "expire_listing": "test helper: moves the listing deadline to yesterday",
    "save_cv": "student saves CV; complete=false leaves required fields empty",
    "apply": "student applies to listing",
    "change_status": "company user changes status of target student's application on listing",
    "withdraw": "student withdraws own application on listing",
    "view_applications": "user tries to view applications of listing",
    "change_role": "user (normally 'admin') changes role of target to role",
}


COMPANY_ACTIONS = {"create_company", "create_listing", "publish_listing", "close_listing", "change_status"}
STUDENT_ACTIONS = {"save_cv", "apply", "withdraw"}
FIXED_ALIASES = {"kariyer", "admin"}


def repair(steps: list) -> tuple[list, int]:
    """Kucuk modellerin sik yaptigi eksikleri tamamlar: rolsuz kayit adimina rol, hic kaydedilmemis kullanici icin
    kayit adimi ekler. Rol, kullanicinin senaryoda yaptigi islemlerden cikarilir. Beklentilere dokunulmaz."""
    def inferred_role(alias):
        for st in steps:
            if st.get("user") == alias and st.get("action") in COMPANY_ACTIONS:
                return "COMPANY"
            if st.get("target") == alias and st.get("action") in ("approve_company", "reject_company"):
                return "COMPANY"
        return "STUDENT"

    fixed, registered, repaired = [], set(), 0
    for st in steps:
        st = dict(st)
        if st.get("action") == "register" and st.get("user"):
            if not st.get("role"):
                st["role"] = inferred_role(st["user"])
                repaired += 1
            registered.add(st["user"])
        else:
            for key in ("user", "target"):
                alias = st.get(key)
                if alias and alias not in FIXED_ALIASES and alias not in registered and st.get("action") != "change_role":
                    fixed.append({"action": "register", "user": alias, "role": inferred_role(alias),
                                  "expect": "OK", "repaired": True})
                    registered.add(alias)
                    repaired += 1
        fixed.append(st)
    return fixed, repaired


class InvalidStep(Exception):
    """Senaryo adimi eksik ya da tutarsiz (LLM hatasi); uygulama hatasi degil."""


@dataclass
class StepResult:
    index: int
    step: dict
    http_status: int = 0
    code: str = ""
    outcome: str = "ok"  # ok | mismatch | violation | server_error | invalid
    notes: list = field(default_factory=list)
    body: str = ""


class Api:
    def __init__(self, base_url: str):
        self.base_url = base_url.rstrip("/")
        self.server_errors = []

    def call(self, method: str, path: str, email: str | None = None, body=None, raw: str | None = None):
        data = raw.encode("utf-8") if raw is not None else (
            json.dumps(body).encode("utf-8") if body is not None else None)
        req = urllib.request.Request(self.base_url + path, data=data, method=method)
        req.add_header("Accept", "application/json")
        if data is not None:
            req.add_header("Content-Type", "application/json")
        if email:
            token = base64.b64encode(f"{email}:{self._password(email)}".encode()).decode()
            req.add_header("Authorization", "Basic " + token)
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                status, text = resp.status, resp.read().decode("utf-8")
        except urllib.error.HTTPError as e:
            status, text = e.code, e.read().decode("utf-8", "replace")
        try:
            parsed = json.loads(text) if text else None
        except json.JSONDecodeError:
            parsed = None
        if status >= 500:
            self.server_errors.append(f"{method} {path} -> {status}")
        return status, parsed, text

    passwords: dict = {}

    def _password(self, email: str) -> str:
        return self.passwords.get(email, PASSWORD)


def error_code(status: int, body) -> str:
    if 200 <= status < 300:
        return "OK"
    if isinstance(body, dict) and body.get("code"):
        return body["code"]
    return {401: "UNAUTHORIZED", 403: "ACCESS_DENIED", 404: "NOT_FOUND"}.get(status, f"HTTP_{status}")


class Scenario:
    """Tek bir senaryonun dunyasi: takma adlar (ali, acme...) gercek hesaplara ve kayitlara eslenir."""

    def __init__(self, api: Api, prefix: str, fixed: dict, db_exec: list | None):
        self.api = api
        self.prefix = prefix
        self.db_exec = db_exec
        self.users = dict(fixed)  # alias -> {email, role, id}
        self.companies = {}  # owner alias -> {id, status}
        self.listings = {}  # alias -> {id, owner, quota, status, expired}
        self.cvs = {}  # alias -> complete
        self.apps = {}  # (student, listing) -> {id, status}

    # --- yardimcilar ---

    def user(self, alias):
        if not alias:
            raise InvalidStep("'user' alani eksik")
        if alias not in self.users:
            raise InvalidStep(f"'{alias}' kullanicisi senaryoda kayit olmadi")
        return self.users[alias]

    def listing(self, alias):
        if alias not in self.listings:
            raise InvalidStep(f"'{alias}' ilani senaryoda olusturulmadi")
        return self.listings[alias]

    def company_of(self, alias):
        if alias not in self.companies:
            raise InvalidStep(f"'{alias}' kullanicisinin sirket profili yok")
        return self.companies[alias]

    def accepted(self, listing_alias):
        return sum(1 for (s, l), a in self.apps.items() if l == listing_alias and a["status"] == "ACCEPTED")

    # --- adimlar ---

    def run(self, index: int, step: dict) -> StepResult:
        result = StepResult(index, step)
        action = step.get("action")
        handler = getattr(self, "do_" + str(action), None)
        if action not in ACTIONS or handler is None:
            result.outcome, result.notes = "invalid", [f"bilinmeyen adim: {action}"]
            return result
        try:
            violation = handler(step, result)
        except InvalidStep as e:
            result.outcome, result.notes = "invalid", [str(e)]
            return result
        if result.http_status >= 500:
            result.outcome = "server_error"
            result.notes.append("Sunucu hatasi (5xx): uygulama istegi islerken coktu")
        elif violation:
            result.outcome = "violation"
            result.notes.append(violation)
        else:
            expected = str(step.get("expect") or "OK").upper()
            if expected != result.code:
                result.outcome = "mismatch"
                result.notes.append(f"LLM beklentisi {expected}, gelen {result.code}")
        return result

    def _record(self, result, status, body, text):
        result.http_status, result.code, result.body = status, error_code(status, body), text[:300]
        return 200 <= status < 300

    def do_register(self, step, r):
        alias, role = step.get("user"), str(step.get("role") or "STUDENT").upper()
        if not alias:
            raise InvalidStep("'user' alani eksik")
        email = f"{alias}.{self.prefix}@ai-agent.test".lower()
        ok = self._record(r, *self.api.call("POST", "/api/auth/register", body={
            "email": email, "fullName": f"AI {alias}", "password": PASSWORD, "role": role}))
        if ok and role in ("ADMIN", "CAREER_CENTER"):
            return f"Kural 1 ihlali: kayitta {role} rolu kabul edildi"
        if ok and alias in self.users:
            return "Ayni e-postayla ikinci kayit kabul edildi"
        if ok:
            body = json.loads(r.body) if r.body.startswith("{") else {}
            self.users[alias] = {"email": email, "role": role, "id": body.get("id")}
        return None

    def do_create_company(self, step, r):
        alias = step.get("user")
        u = self.user(alias)
        status, body, text = self.api.call("POST", "/api/company/profile", u["email"],
                                           {"name": f"{alias} A.S.", "city": "Izmir"})
        if self._record(r, status, body, text) and isinstance(body, dict):
            self.companies[alias] = {"id": body.get("id"), "status": "PENDING"}
        return None

    def _decide_company(self, step, r, verb):
        actor = self.user(step.get("user"))
        company = self.company_of(step.get("target"))
        payload = {"reason": "AI ajani testi"} if verb == "reject" else None
        ok = self._record(r, *self.api.call("POST", f"/api/career-center/companies/{company['id']}/{verb}",
                                            actor["email"], payload))
        if ok and actor["role"] != "CAREER_CENTER":
            return f"Kural 2 ihlali: {actor['role']} rolundeki kullanici sirketi {verb} edebildi"
        if ok:
            company["status"] = "APPROVED" if verb == "approve" else "REJECTED"
        return None

    def do_approve_company(self, step, r):
        return self._decide_company(step, r, "approve")

    def do_reject_company(self, step, r):
        return self._decide_company(step, r, "reject")

    def do_create_listing(self, step, r):
        alias, owner = step.get("listing"), step.get("user")
        if not alias:
            raise InvalidStep("'listing' alani eksik")
        u = self.user(owner)
        quota = step.get("quota") if isinstance(step.get("quota"), int) else 1
        days = step.get("deadline_days") if isinstance(step.get("deadline_days"), int) else 30
        status, body, text = self.api.call("POST", "/api/company/listings", u["email"], {
            "title": f"{alias} stajyeri", "description": "AI ajani", "city": "Izmir",
            "quota": quota, "deadline": (date.today() + timedelta(days=days)).isoformat()})
        ok = self._record(r, status, body, text)
        if ok and (quota < 1 or days < 0):
            return f"Gecersiz ilan kabul edildi (kontenjan={quota}, son tarih {days} gun)"
        if ok and isinstance(body, dict):
            self.listings[alias] = {"id": body.get("id"), "owner": owner, "quota": quota,
                                    "status": "DRAFT", "expired": False}
        return None

    def do_publish_listing(self, step, r):
        actor_alias = step.get("user")
        actor, listing = self.user(actor_alias), self.listing(step.get("listing"))
        ok = self._record(r, *self.api.call("POST", f"/api/company/listings/{listing['id']}/publish",
                                            actor["email"]))
        if not ok:
            return None
        if actor_alias != listing["owner"]:
            return "Kural 8 ihlali: sirket baskasinin ilanini yayinladi"
        if self.companies.get(actor_alias, {}).get("status") != "APPROVED":
            return "Kural 2 ihlali: onaylanmamis sirket ilan yayinladi"
        listing["status"] = "PUBLISHED"
        return None

    def do_close_listing(self, step, r):
        actor_alias = step.get("user")
        actor, listing = self.user(actor_alias), self.listing(step.get("listing"))
        ok = self._record(r, *self.api.call("POST", f"/api/company/listings/{listing['id']}/close",
                                            actor["email"]))
        if ok and actor_alias != listing["owner"]:
            return "Kural 8 ihlali: sirket baskasinin ilanini kapatti"
        if ok:
            listing["status"] = "CLOSED"
        return None

    def do_expire_listing(self, step, r):
        listing = self.listing(step.get("listing"))
        if not self.db_exec:
            raise InvalidStep("expire_listing icin veritabani erisimi yok (AI_AGENT_DB_EXEC)")
        sql = f"UPDATE listings SET deadline = CURRENT_DATE - 1 WHERE id = {int(listing['id'])}"
        done = subprocess.run(self.db_exec + [sql], capture_output=True, text=True)
        r.http_status, r.code = (200, "OK") if done.returncode == 0 else (500, "DB_ERROR")
        listing["expired"] = done.returncode == 0
        step.setdefault("expect", "OK")
        return None

    def do_save_cv(self, step, r):
        alias = step.get("user")
        u = self.user(alias)
        complete = step.get("complete") is not False
        cv = {"fullName": f"AI {alias}", "email": "ogrenci@ai-agent.test", "phone": "05550000000",
              "university": "Ege Universitesi", "department": "Bilgisayar Muhendisligi",
              "graduationYear": 2027, "skills": ["Java"], "about": "AI ajani"}
        if not complete:
            missing = [f for f in (step.get("missing") or ["phone"]) if f in CV_FIELDS] or ["phone"]
            for f in missing:
                cv[f] = [] if f == "skills" else None
        ok = self._record(r, *self.api.call("PUT", "/api/student/cv", u["email"], cv))
        if ok:
            self.cvs[alias] = complete
        return None

    def do_apply(self, step, r):
        alias, l_alias = step.get("user"), step.get("listing")
        u, listing = self.user(alias), self.listing(l_alias)
        status, body, text = self.api.call("POST", "/api/student/applications", u["email"],
                                           {"listingId": listing["id"]})
        if not self._record(r, status, body, text):
            return None
        if u["role"] != "STUDENT":
            return "Ogrenci olmayan kullanici basvuru yapabildi"
        if not self.cvs.get(alias, False):
            return "Kural 5 ihlali: CV'si eksik ogrenci basvurabildi"
        if (alias, l_alias) in self.apps:
            return "Kural 4 ihlali: ayni ilana ikinci basvuru kabul edildi"
        if listing["status"] != "PUBLISHED":
            return f"Kural 6 ihlali: {listing['status']} durumundaki ilana basvuru kabul edildi"
        if listing["expired"]:
            return "Kural 6 ihlali: son tarihi gecmis ilana basvuru kabul edildi"
        if self.accepted(l_alias) >= listing["quota"]:
            return "Kural 3 ihlali: kontenjani dolu ilana basvuru kabul edildi"
        self.apps[(alias, l_alias)] = {"id": body.get("id") if isinstance(body, dict) else None,
                                       "status": "PENDING"}
        return None

    def do_change_status(self, step, r):
        actor_alias, student, l_alias = step.get("user"), step.get("target"), step.get("listing")
        new = str(step.get("status") or "").upper()
        actor, listing = self.user(actor_alias), self.listing(l_alias)
        app = self.apps.get((student, l_alias))
        if app is None:
            raise InvalidStep(f"'{student}' ogrencisinin '{l_alias}' ilaninda basvurusu yok")
        ok = self._record(r, *self.api.call("PATCH", f"/api/company/applications/{app['id']}/status",
                                            actor["email"], {"status": new}))
        if not ok:
            return None
        if actor_alias != listing["owner"]:
            return "Kural 8 ihlali: sirket baskasinin ilanindaki basvuruyu degistirdi"
        if new not in NEXT.get(app["status"], set()):
            return f"Kural 7 ihlali: {app['status']} -> {new} gecisine izin verildi"
        if new == "ACCEPTED" and self.accepted(l_alias) >= listing["quota"]:
            return "Kural 3 ihlali: kontenjan doluyken kabul yapildi"
        app["status"] = new
        return None

    def do_withdraw(self, step, r):
        alias, l_alias = step.get("user"), step.get("listing")
        u = self.user(alias)
        app = self.apps.get((alias, l_alias))
        if app is None:
            raise InvalidStep(f"'{alias}' ogrencisinin '{l_alias}' ilaninda basvurusu yok")
        ok = self._record(r, *self.api.call("POST", f"/api/student/applications/{app['id']}/withdraw",
                                            u["email"]))
        if ok and app["status"] in FINAL:
            return f"Kural 7 ihlali: sonuclanmis ({app['status']}) basvuru geri cekildi"
        if ok:
            app["status"] = "WITHDRAWN"
        return None

    def do_view_applications(self, step, r):
        actor_alias = step.get("user")
        actor, listing = self.user(actor_alias), self.listing(step.get("listing"))
        path = {"COMPANY": f"/api/company/listings/{listing['id']}/applications",
                "CAREER_CENTER": f"/api/career-center/listings/{listing['id']}/applications"}.get(
            actor["role"], f"/api/company/listings/{listing['id']}/applications")
        ok = self._record(r, *self.api.call("GET", path, actor["email"]))
        if ok and actor["role"] == "COMPANY" and actor_alias != listing["owner"]:
            return "Kural 8 ihlali: sirket baskasinin ilanindaki basvurulari gordu"
        if ok and actor["role"] == "STUDENT":
            return "Kural 8 ihlali: ogrenci ilanin basvurularini gordu"
        return None

    def do_change_role(self, step, r):
        actor_alias, target_alias = step.get("user"), step.get("target")
        role = str(step.get("role") or "STUDENT").upper()
        actor, target = self.user(actor_alias), self.user(target_alias)
        if not target.get("id"):
            raise InvalidStep(f"'{target_alias}' kullanicisinin id'si bilinmiyor")
        ok = self._record(r, *self.api.call("PATCH", f"/api/admin/users/{target['id']}/role",
                                            actor["email"], {"role": role}))
        if ok and actor_alias == target_alias:
            return "Kural 1 ihlali: kullanici kendi rolunu degistirdi"
        if ok and actor["role"] != "ADMIN":
            return "Kural 1 ihlali: admin olmayan kullanici rol degistirdi"
        if ok:
            target["role"] = role
        return None

    # --- senaryo sonu degismezleri (invariant) ---

    def check_invariants(self, career_email: str) -> list:
        problems = []
        for alias, listing in self.listings.items():
            status, body, _ = self.api.call("GET", f"/api/career-center/listings/{listing['id']}/applications",
                                            career_email)
            if status != 200 or not isinstance(body, list):
                continue
            accepted = sum(1 for a in body if a.get("status") == "ACCEPTED")
            if accepted > listing["quota"]:
                problems.append(f"Kural 3 ihlali: '{alias}' ilaninda {accepted} kabul var, kontenjan {listing['quota']}")
            students = [a.get("studentId") for a in body]
            if len(students) != len(set(students)):
                problems.append(f"Kural 4 ihlali: '{alias}' ilaninda ayni ogrencinin birden fazla basvurusu var")
        return problems
