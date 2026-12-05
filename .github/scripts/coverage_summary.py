"""Write the JaCoCo coverage and the test counts as markdown, for the job summary of GitHub Actions."""
import glob
import sys
import xml.etree.ElementTree as ET

REPORT = "build/reports/jacoco/test/jacocoTestReport.xml"
RESULTS = ["build/test-results/test/*.xml", "build/test-results/smokeTest/*.xml"]
COUNTERS = ["INSTRUCTION", "BRANCH", "LINE", "METHOD", "CLASS"]


def percent(node, kind):
    counter = next((c for c in node.findall("counter") if c.get("type") == kind), None)
    if counter is None:
        return "-"
    covered, missed = int(counter.get("covered")), int(counter.get("missed"))
    total = covered + missed
    return "-" if total == 0 else f"{100 * covered / total:.1f} %"


def tests():
    total = failed = skipped = 0
    for path in (p for pattern in RESULTS for p in glob.glob(pattern)):
        suite = ET.parse(path).getroot()
        total += int(suite.get("tests", 0))
        failed += int(suite.get("failures", 0)) + int(suite.get("errors", 0))
        skipped += int(suite.get("skipped", 0))
    return total, failed, skipped


def main():
    total, failed, skipped = tests()
    print("## Tests\n")
    print(f"{total} tests, {failed} failed, {skipped} skipped\n")
    try:
        report = ET.parse(REPORT).getroot()
    except (OSError, ET.ParseError):
        print("No coverage report was written.")
        return 0
    print("## Coverage\n")
    print("| Package | " + " | ".join(c.title() for c in COUNTERS) + " |")
    print("|---|" + "---:|" * len(COUNTERS))
    print("| **Total** | " + " | ".join(percent(report, c) for c in COUNTERS) + " |")
    for package in sorted(report.findall("package"), key=lambda p: p.get("name")):
        name = package.get("name").replace("/", ".")
        print(f"| `{name}` | " + " | ".join(percent(package, c) for c in COUNTERS) + " |")
    return 0


if __name__ == "__main__":
    sys.exit(main())
