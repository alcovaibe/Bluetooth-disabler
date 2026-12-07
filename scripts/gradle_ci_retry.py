#!/usr/bin/env python3
"""Retry a Gradle invocation only for a confirmed dependency-download rate limit."""
import re
import subprocess
import sys
import time

RATE_LIMIT = re.compile(r"Received status code 429 from server|HTTP(?: status(?: code)?)? 429|429 Too Many Requests", re.I)
DEPENDENCY_ERROR = re.compile(r"Could not (?:resolve|download|get resource|GET|HEAD)", re.I)
REAL_FAILURE = re.compile(r"There were failing tests|tests? failed|Lint found (?:fatal )?errors|Compilation error|^e: .*\.kt:", re.I | re.M)
DELAYS = (30, 60, 120)


def should_retry(log):
    return bool(RATE_LIMIT.search(log) and DEPENDENCY_ERROR.search(log)
                and not REAL_FAILURE.search(log))


def gradle_command(args):
    # Preserve an explicit caller-selected console mode; Gradle rejects duplicates.
    options = [] if any(arg == "--console" or arg.startswith("--console=") for arg in args) else ["--console=plain"]
    return ["./gradlew", *options, *args]


def main(args):
    if not args:
        return 2
    for attempt in range(len(DELAYS) + 1):
        lines = []
        with subprocess.Popen(
            gradle_command(args), stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT, text=True, errors="replace"
        ) as process:
            for line in process.stdout:
                print(line, end="", flush=True)
                lines.append(line)
            status = process.wait()
        if status == 0:
            return 0
        if attempt == len(DELAYS) or not should_retry("".join(lines)):
            return status
        delay = DELAYS[attempt]
        print(f"::warning::Gradle dependency HTTP 429; retrying in {delay}s (attempt {attempt + 2}/{len(DELAYS) + 1})", flush=True)
        time.sleep(delay)
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
