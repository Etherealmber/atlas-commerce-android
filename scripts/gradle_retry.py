"""Run a Gradle validation command with bounded retries for Maven HTTP 429s only."""

from __future__ import annotations

import argparse
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path
from typing import Sequence

_RATE_LIMIT = re.compile(
    r"(?:received\s+status\s+code\s+429|http(?:\s+error)?\s+429|"
    r"status(?:\s+code)?\s*[:=]?\s*429|response\s+code\s*[:=]?\s*429)",
    re.IGNORECASE,
)
_MAVEN_ARTIFACT_URL = re.compile(
    r"https?://[^\s\"'<>]+/(?:maven2|repository|m2)/[^\s\"'<>]+",
    re.IGNORECASE,
)
_DEPENDENCY_RESOLUTION = re.compile(
    r"could not (?:resolve|download|get resource|get)\b|failed to (?:resolve|download)\b",
    re.IGNORECASE,
)
_DIAGNOSTIC = re.compile(
    r"(^e: |FAILURE:|What went wrong:|Execution failed for task|Caused by:|"
    r"Unresolved reference|Compilation error|No matching variant|Could not resolve|"
    r"Could not find|Could not get|Received status code|FAILED$|error:)",
    re.IGNORECASE,
)


def is_retryable_maven_rate_limit(output: str) -> bool:
    """Recognize a Maven artifact resolution failure caused by HTTP 429.

    This intentionally does not retry application HTTP 429 responses, compilation/test
    failures, or generic Gradle errors. Retrying never converts a failed validation into a
    success: the full command must exit successfully on a later attempt.
    """
    return bool(
        _RATE_LIMIT.search(output)
        and _MAVEN_ARTIFACT_URL.search(output)
        and _DEPENDENCY_RESOLUTION.search(output)
    )


def should_retry(exit_code: int, output: str, attempt: int, max_attempts: int) -> bool:
    """Return whether this failed attempt qualifies for another bounded retry."""
    return (
        exit_code != 0
        and attempt < max_attempts
        and is_retryable_maven_rate_limit(output)
    )


def _attempt_path(log_path: Path, attempt: int) -> Path:
    return log_path.with_name(f"{log_path.stem}.attempt-{attempt}{log_path.suffix}")


def _run_attempt(command: Sequence[str], log_path: Path) -> tuple[int, str]:
    log_path.parent.mkdir(parents=True, exist_ok=True)
    chunks: list[str] = []
    with log_path.open("w", encoding="utf-8") as log:
        try:
            process = subprocess.Popen(
                command,
                stdout=subprocess.PIPE,
                stderr=subprocess.STDOUT,
                text=True,
                encoding="utf-8",
                errors="replace",
                bufsize=1,
            )
        except OSError as error:
            message = f"Could not start Gradle command: {error}\n"
            sys.stdout.write(message)
            log.write(message)
            return 127, message

        assert process.stdout is not None
        for line in process.stdout:
            sys.stdout.write(line)
            sys.stdout.flush()
            log.write(line)
            chunks.append(line)
        process.stdout.close()
        return_code = process.wait()
    return return_code, "".join(chunks)


def _write_failure_summary(summary_path: str | None, output: str, attempts: int) -> None:
    if not summary_path:
        return
    lines = output.splitlines()
    selected = [line for line in lines if _DIAGNOSTIC.search(line)]
    if not selected:
        selected = lines[-60:]
    detail = "\n".join(selected[-40:])[-3000:]
    summary = Path(summary_path)
    summary.parent.mkdir(parents=True, exist_ok=True)
    with summary.open("a", encoding="utf-8") as stream:
        stream.write(f"## Gradle validation failed after {attempts} attempt(s)\n\n```text\n")
        stream.write(detail)
        stream.write("\n```\n")
    annotation = detail.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")
    print(f"::error title=Gradle validation failure::{annotation}")


def _write_retry_success_summary(summary_path: str | None, succeeded_on: int) -> None:
    if not summary_path or succeeded_on <= 1:
        return
    summary = Path(summary_path)
    summary.parent.mkdir(parents=True, exist_ok=True)
    with summary.open("a", encoding="utf-8") as stream:
        stream.write(
            "## Gradle dependency retry\n\n"
            f"Maven returned HTTP 429 during dependency resolution; the complete validation passed "
            f"on attempt {succeeded_on}.\n"
        )


def run_with_retries(
    command: Sequence[str],
    *,
    log_path: Path,
    summary_path: str | None = None,
    max_attempts: int = 4,
    initial_delay_seconds: int = 15,
    sleep=time.sleep,
) -> int:
    """Run a command, retrying only Maven HTTP 429 dependency failures with backoff."""
    last_code = 1
    last_output = ""
    completed_attempts = 0
    for attempt in range(1, max_attempts + 1):
        completed_attempts = attempt
        attempt_log = _attempt_path(log_path, attempt)
        print(f"::group::Gradle validation attempt {attempt}/{max_attempts}")
        last_code, last_output = _run_attempt(command, attempt_log)
        print("::endgroup::")
        shutil.copyfile(attempt_log, log_path)

        if last_code == 0:
            _write_retry_success_summary(summary_path, attempt)
            if attempt > 1:
                print(f"::notice title=Gradle validation recovered::Full validation passed on retry {attempt}/{max_attempts}.")
            return 0

        if not should_retry(last_code, last_output, attempt, max_attempts):
            break

        delay = initial_delay_seconds * (2 ** (attempt - 1))
        print(
            "::warning title=Transient Maven repository rate limit::"
            f"Dependency resolution received HTTP 429 on attempt {attempt}/{max_attempts}; "
            f"retrying the full Gradle validation in {delay} seconds. "
            "The check remains failed unless a complete retry succeeds."
        )
        sleep(delay)

    _write_failure_summary(summary_path, last_output, completed_attempts)
    return last_code if last_code != 0 else 1


def _parse_args(argv: Sequence[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--log-file", required=True, help="Path for the final-attempt Gradle log")
    parser.add_argument("--summary", default=None, help="Optional GitHub Actions step summary path")
    parser.add_argument("--max-attempts", type=int, default=4)
    parser.add_argument("--initial-delay-seconds", type=int, default=15)
    parser.add_argument("command", nargs=argparse.REMAINDER, help="Gradle command, after --")
    args = parser.parse_args(argv)
    if args.max_attempts < 1:
        parser.error("--max-attempts must be at least 1")
    if args.initial_delay_seconds < 0:
        parser.error("--initial-delay-seconds cannot be negative")
    if args.command and args.command[0] == "--":
        args.command = args.command[1:]
    if not args.command:
        parser.error("provide the Gradle command after --")
    return args


def main(argv: Sequence[str] | None = None) -> int:
    args = _parse_args(sys.argv[1:] if argv is None else argv)
    return run_with_retries(
        args.command,
        log_path=Path(args.log_file),
        summary_path=args.summary,
        max_attempts=args.max_attempts,
        initial_delay_seconds=args.initial_delay_seconds,
    )


if __name__ == "__main__":
    raise SystemExit(main())
