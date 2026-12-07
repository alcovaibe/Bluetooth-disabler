#!/usr/bin/env python3
"""Validate raw AndroidJUnitRunner output and emit machine-readable JUnit results."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET


def parse(log):
    fields = {}
    cases = {}
    starts = set()
    totals = set()
    final_codes = []
    for line in log.splitlines():
        if line.startswith("INSTRUMENTATION_STATUS: "):
            key, sep, value = line.removeprefix("INSTRUMENTATION_STATUS: ").partition("=")
            if sep:
                fields[key] = value
        elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
            code = int(line.split(": ", 1)[1])
            if "numtests" in fields:
                totals.add(int(fields["numtests"]))
            identity = (fields.get("class"), fields.get("test"))
            if code == 1:
                if not all(identity) or identity in starts:
                    raise ValueError("Invalid or duplicate test start")
                starts.add(identity)
            elif code in (0, -1, -2, -3, -4):
                if not all(identity) or identity in cases:
                    raise ValueError("Invalid or duplicate terminal test result")
                cases[identity] = (code, fields.get("stack", ""))
            else:
                raise ValueError(f"Unexpected instrumentation status {code}")
            fields = {}
        elif line.startswith("INSTRUMENTATION_CODE: "):
            final_codes.append(int(line.split(": ", 1)[1]))
    if (final_codes != [-1] or re.search(r"INSTRUMENTATION_(?:FAILED|ABORTED)|INSTRUMENTATION_RESULT: shortMsg=", log)):
        raise ValueError("Instrumentation did not finish normally")
    if totals != {len(cases)} or not cases or not starts.issubset(cases):
        raise ValueError("Missing or incomplete instrumentation results")
    for identity, (code, _) in cases.items():
        if code != -3 and identity not in starts:
            raise ValueError("Terminal result without test start")
    return cases


def write_report(cases, destination):
    failed = sum(code in (-1, -2) for code, _ in cases.values())
    skipped = sum(code in (-3, -4) for code, _ in cases.values())
    suite = ET.Element("testsuite", name="AndroidJUnitRunner", tests=str(len(cases)),
                       failures=str(failed), errors="0", skipped=str(skipped))
    for (klass, test), (code, stack) in cases.items():
        case = ET.SubElement(suite, "testcase", classname=klass, name=test)
        if code in (-1, -2):
            ET.SubElement(case, "failure", message="Instrumentation test failed").text = stack
        elif code in (-3, -4):
            ET.SubElement(case, "skipped")
    destination.parent.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(suite).write(destination, encoding="utf-8", xml_declaration=True)
    return failed, len(cases) - skipped


def main(path):
    log = Path(path).read_text(encoding="utf-8", errors="replace")
    try:
        cases = parse(log)
        failures, executed = write_report(cases, Path(
            "app/build/outputs/androidTest-results/connected/TEST-instrumentation.xml"))
        if failures or not executed or not re.search(r"(?m)^OK \(\d+ tests?\)\s*$", log):
            raise ValueError("Instrumentation did not report a successful non-empty suite")
        print(f"Instrumentation: {executed} executed, {failures} failed")
        return 0
    except ValueError as error:
        print(error, file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
