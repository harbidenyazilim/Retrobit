#!/usr/bin/env python3
"""Validate Retrobit PlayerInput logcat reports against the physical acceptance limits."""

import argparse
from dataclasses import dataclass, field
from datetime import datetime, timedelta
from pathlib import Path
import re
import sys

THREADTIME_PREFIX = r"\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d{3}\s+"
REPORT = re.compile(
    r"^\s*(?:" + THREADTIME_PREFIX + r")?I/PlayerInput\(\s*\d+\):\s+"
    r"Event age ms samples=(\d+)(?: invalid=(-?\d+))? "
    r"p50=(-?\d+) p95=(-?\d+) max=(-?\d+)\s*$"
)
TIMESTAMP = re.compile(r"^\s*(\d{2})-(\d{2})\s+(\d{2}):(\d{2}):(\d{2})\.(\d{3})")
P50_LIMIT = 16
P95_LIMIT = 32
MAX_LIMIT = 64


@dataclass(frozen=True)
class Report:
    line: int = field(compare=False)
    samples: int
    p50: int
    p95: int
    max: int
    invalid_age_count: int
    time: datetime | None


def parse_reports(lines):
    reports = []
    previous_time = None
    for line_number, line in enumerate(lines, 1):
        match = REPORT.match(line)
        if not match:
            continue
        samples, invalid_age_count, p50, p95, maximum = match.groups()
        timestamp = None
        time_match = TIMESTAMP.match(line)
        if time_match:
            month, day, hour, minute, second, millis = map(int, time_match.groups())
            timestamp = datetime(2000, month, day, hour, minute, second, millis * 1_000)
            if previous_time is not None and timestamp < previous_time - timedelta(days=180):
                timestamp += timedelta(days=366)
            previous_time = timestamp
        reports.append(Report(
            line=line_number,
            samples=int(samples),
            p50=int(p50),
            p95=int(p95),
            max=int(maximum),
            invalid_age_count=int(invalid_age_count or 0),
            time=timestamp,
        ))
    return reports


def split_runs(reports):
    runs = []
    current = []
    for report in reports:
        if current and report.samples <= current[-1].samples:
            if report != current[-1]:
                runs.append(current)
                current = []
            else:
                continue
        current.append(report)
    if current:
        runs.append(current)
    return runs


def check_runs(runs, min_runs, min_events, min_seconds):
    errors = []
    if len(runs) < min_runs:
        errors.append(f"Expected at least {min_runs} runs, found {len(runs)}.")
    for index, run in enumerate(runs, 1):
        label = f"Run {index}"
        final = run[-1]
        if run[0].samples != 64:
            errors.append(f"{label}: first report starts at samples={run[0].samples}, expected 64.")
        if final.samples < min_events:
            errors.append(f"{label}: {final.samples} events, expected at least {min_events}.")
        for position, report in enumerate(run):
            if position and report.samples != run[position - 1].samples + 64:
                errors.append(f"{label}, line {report.line}: sample counter did not advance by 64.")
            if report.invalid_age_count < 0 or report.invalid_age_count > report.samples:
                errors.append(f"{label}, line {report.line}: invalid negative-age count is inconsistent.")
            if report.invalid_age_count > 0:
                errors.append(
                    f"{label}, line {report.line}: {report.invalid_age_count} invalid negative event ages; "
                    "negative ages cannot be accepted as zero."
                )
            if report.p50 < 0 or report.p95 < 0 or report.max < 0:
                errors.append(f"{label}, line {report.line}: negative event-age percentile.")
            if not report.p50 <= report.p95 <= report.max:
                errors.append(f"{label}, line {report.line}: inconsistent percentiles.")
            if report.p50 > P50_LIMIT or report.p95 > P95_LIMIT or report.max > MAX_LIMIT:
                errors.append(
                    f"{label}, line {report.line}: p50={report.p50}, p95={report.p95}, "
                    f"max={report.max}; limits are {P50_LIMIT}/{P95_LIMIT}/{MAX_LIMIT} ms."
                )
        if min_seconds:
            if any(report.time is None for report in run):
                errors.append(f"{label}: threadtime timestamps are required for the duration check.")
            else:
                duration = (final.time - run[0].time).total_seconds()
                if duration < min_seconds:
                    errors.append(f"{label}: {duration:.1f}s, expected at least {min_seconds}s.")
    return errors


def self_test():
    def make_run(
        start_seconds, p95=20, maximum=40, reports=8, spacing=10, timestamps=True,
        invalid_ages=0, include_invalid=True
    ):
        lines = []
        start = datetime(2000, 11, 28) + timedelta(seconds=start_seconds)
        invalid_field = f" invalid={invalid_ages}" if include_invalid else ""
        for index in range(reports):
            timestamp = start + timedelta(seconds=index * spacing)
            prefix = f"{timestamp:%m-%d %H:%M:%S.%f}"[:-3] + " " if timestamps else ""
            lines.append(
                prefix + f"I/PlayerInput(1): Event age ms samples={(index + 1) * 64}"
                + invalid_field + f" p50=8 p95={p95} max={maximum}"
            )
        return lines

    passing = sum((make_run(index * 100) for index in range(3)), [])
    assert not check_runs(split_runs(parse_reports(passing)), 3, 500, 60)
    assert len(split_runs(parse_reports(passing))) == 3
    assert check_runs(split_runs(parse_reports(make_run(0, p95=33))), 1, 500, 60)
    assert check_runs(split_runs(parse_reports(make_run(0, reports=7))), 1, 500, 60)
    assert check_runs(split_runs(parse_reports(make_run(0, spacing=5))), 1, 500, 60)
    assert check_runs(split_runs(parse_reports(make_run(0)[1:])), 1, 500, 60)
    without_timestamps = make_run(0, timestamps=False)
    assert len(parse_reports(without_timestamps)) == 8
    assert check_runs(split_runs(parse_reports(without_timestamps)), 1, 500, 60)

    legacy = make_run(0, include_invalid=False)
    assert not check_runs(split_runs(parse_reports(legacy)), 1, 500, 60)

    valid = passing[0]
    assert parse_reports([valid.replace("I/PlayerInput(", "I/PlayerInputExtra(")]) == []
    assert parse_reports([valid.replace("I/PlayerInput(", "I/OtherInput(")]) == []
    assert parse_reports(["unrelated prefix " + valid]) == []
    assert parse_reports([valid + " trailing payload"]) == []

    run = make_run(0)
    duplicated = run[:2] + [run[1]] + run[2:]
    duplicate_runs = split_runs(parse_reports(duplicated))
    assert len(duplicate_runs) == 1
    assert len(duplicate_runs[0]) == len(run)
    assert not check_runs(duplicate_runs, 1, 500, 60)

    truncated = make_run(0, reports=2)
    restarted = sum((make_run(100 + index * 100) for index in range(3)), [])
    reset_runs = split_runs(parse_reports(truncated + restarted))
    assert [len(run) for run in reset_runs] == [2, 8, 8, 8]
    assert not check_runs(reset_runs[1:], 3, 500, 60)

    invalid = make_run(0)
    invalid[-1] = invalid[-1].replace("invalid=0", "invalid=1")
    assert any(
        "invalid negative event ages" in error
        for error in check_runs(split_runs(parse_reports(invalid)), 1, 500, 60)
    )
    invalid[-1] = invalid[-1].replace("invalid=1", "invalid=-1")
    assert any(
        "invalid negative-age count is inconsistent" in error
        for error in check_runs(split_runs(parse_reports(invalid)), 1, 500, 60)
    )
    negative = make_run(0)
    negative[-1] = negative[-1].replace("p50=8", "p50=-1")
    assert any(
        "negative event-age percentile" in error
        for error in check_runs(split_runs(parse_reports(negative)), 1, 500, 60)
    )
    print("Self-test passed.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("log", nargs="?", type=Path, help="Saved adb logcat -v threadtime output")
    parser.add_argument("--runs", type=int, default=3)
    parser.add_argument("--min-events", type=int, default=500)
    parser.add_argument("--min-seconds", type=float, default=60.0)
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        self_test()
        return 0
    if args.log is None:
        parser.error("a log file is required unless --self-test is used")
    if args.runs < 1 or args.min_events < 64 or args.min_seconds < 0:
        parser.error("runs >= 1, min-events >= 64 and min-seconds >= 0 are required")

    runs = split_runs(parse_reports(args.log.read_text(encoding="utf-8", errors="replace").splitlines()))
    errors = check_runs(runs, args.runs, args.min_events, args.min_seconds)
    for index, run in enumerate(runs, 1):
        duration = "unknown"
        if run[0].time is not None and run[-1].time is not None:
            duration = f"{(run[-1].time - run[0].time).total_seconds():.1f}s"
        print(
            f"Run {index}: events={run[-1].samples}, reports={len(run)}, "
            f"duration={duration}, last=p50:{run[-1].p50}/p95:{run[-1].p95}/max:{run[-1].max} ms"
        )
    for error in errors:
        print(f"FAIL: {error}", file=sys.stderr)
    if errors:
        return 1
    print(f"PASS: {len(runs)} runs meet the event-age acceptance limits.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
