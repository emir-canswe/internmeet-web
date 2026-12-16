"""JUnit XML raporlarini okuyup GitHub Actions ozetine (Markdown) tablo yazar.

Kullanim: python scripts/ci/test_summary.py "<Baslik>" <rapor_klasoru> [jacoco.csv]
Basarisiz test varsa ayrintilari da listeler. Cikis kodu her zaman 0'dir;
testlerin basarisizligini Maven zaten raporlar.
"""
import csv
import glob
import os
import sys
import xml.etree.ElementTree as ET


def main() -> None:
    title, report_dir = sys.argv[1], sys.argv[2]
    jacoco_csv = sys.argv[3] if len(sys.argv) > 3 else None

    rows, failures = [], []
    totals = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0}
    for path in sorted(glob.glob(os.path.join(report_dir, "TEST-*.xml"))):
        suite = ET.parse(path).getroot()
        counts = {k: int(suite.get(k, 0)) for k in totals}
        for k in totals:
            totals[k] += counts[k]
        name = suite.get("name", "").rsplit(".", 1)[-1]
        ok = counts["failures"] + counts["errors"] == 0
        rows.append(f"| {'✅' if ok else '❌'} | `{name}` | {counts['tests']} | "
                    f"{counts['failures'] + counts['errors']} | {counts['skipped']} |")
        for case in suite.iter("testcase"):
            problem = case.find("failure")
            if problem is None:
                problem = case.find("error")
            if problem is not None:
                message = (problem.get("message") or "").replace("\n", " ")[:300]
                failures.append(f"- `{name}.{case.get('name')}`: {message}")

    failed = totals["failures"] + totals["errors"]
    passed = totals["tests"] - failed - totals["skipped"]
    out = [f"## {'✅' if failed == 0 else '❌'} {title}", ""]
    if not rows:
        out.append("_Test raporu bulunamadı._")
    else:
        out += [f"**{totals['tests']}** test: **{passed}** başarılı, **{failed}** başarısız, "
                f"**{totals['skipped']}** atlandı", "",
                "| | Test sınıfı | Test | Başarısız | Atlanan |", "|---|---|---|---|---|", *rows]
    if failures:
        out += ["", "### Başarısız testler", *failures]
    if jacoco_csv and os.path.exists(jacoco_csv):
        missed = covered = 0
        with open(jacoco_csv, encoding="utf-8") as f:
            for r in csv.DictReader(f):
                missed += int(r["LINE_MISSED"])
                covered += int(r["LINE_COVERED"])
        if missed + covered:
            out += ["", f"**Satır kapsamı (JaCoCo):** %{100 * covered / (missed + covered):.1f}"]

    text = "\n".join(out) + "\n"
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as f:
            f.write(text)
    sys.stdout.buffer.write(text.encode("utf-8"))


if __name__ == "__main__":
    main()
