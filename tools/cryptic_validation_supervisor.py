#!/usr/bin/env python3
"""Run the pinned CRYPTIC software validation suite with bounded workloads.

This is a local validation harness. It does not connect to a pool, submit shares,
configure wallets, or perform payment operations.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

PINNED_CORE_COMMIT = "c4708f92d8aa1489e78c2e75aebb26623de1df6c"
MAX_TIMEOUT_SECONDS = 1800


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat()


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def run_step(name: str, argv: list[str], cwd: Path, timeout: int, log_dir: Path) -> dict[str, Any]:
    log_path = log_dir / (name.replace(" ", "_") + ".log")
    started = time.monotonic()
    record: dict[str, Any] = {
        "name": name,
        "argv": argv,
        "cwd": str(cwd),
        "started_at": utc_now(),
        "log": str(log_path),
    }
    try:
        completed = subprocess.run(
            argv,
            cwd=str(cwd),
            stdin=subprocess.DEVNULL,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
            errors="replace",
            timeout=timeout,
            check=False,
            env={**os.environ, "PYTHONUNBUFFERED": "1"},
        )
        output = completed.stdout or ""
        log_path.write_text(output, encoding="utf-8")
        record.update({
            "status": "passed" if completed.returncode == 0 else "failed",
            "return_code": completed.returncode,
            "output_tail": output.splitlines()[-30:],
        })
    except subprocess.TimeoutExpired as exc:
        output = exc.stdout or ""
        if isinstance(output, bytes):
            output = output.decode("utf-8", errors="replace")
        log_path.write_text(str(output) + f"\nTIMEOUT after {timeout}s\n", encoding="utf-8")
        record.update({"status": "timeout", "return_code": None, "output_tail": str(output).splitlines()[-30:]})
    except OSError as exc:
        log_path.write_text(f"EXECUTION ERROR: {exc}\n", encoding="utf-8")
        record.update({"status": "error", "return_code": None, "error": str(exc)})
    record["duration_seconds"] = round(time.monotonic() - started, 3)
    record["finished_at"] = utc_now()
    state = record["status"].upper()
    print(f"[{state}] {name} ({record['duration_seconds']}s)")
    if record.get("output_tail"):
        for line in record["output_tail"][-8:]:
            print(f"  {line}")
    if record.get("error"):
        print(f"  {record['error']}")
    return record


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--core", type=Path, default=Path(__file__).resolve().parents[1] / "vendor" / "cryptic-core")
    parser.add_argument("--log-dir", type=Path, default=Path("artifacts/cryptic-validation"))
    parser.add_argument("--timeout-seconds", type=int, default=600)
    args = parser.parse_args()

    if not 30 <= args.timeout_seconds <= MAX_TIMEOUT_SECONDS:
        parser.error(f"--timeout-seconds must be between 30 and {MAX_TIMEOUT_SECONDS}")

    root = Path(__file__).resolve().parents[1]
    core = args.core.expanduser().resolve()
    log_dir = args.log_dir.expanduser().resolve()
    log_dir.mkdir(parents=True, exist_ok=True)
    report: dict[str, Any] = {
        "schema": "cryptic-validation-report/v1",
        "started_at": utc_now(),
        "pinned_commit": PINNED_CORE_COMMIT,
        "core_path": str(core),
        "steps": [],
        "status": "failed",
        "scope": "bounded local software validation only",
    }

    if not (core / "src" / "mining" / "unified_engine.py").is_file():
        report["error"] = f"CRYPTIC core not found or incomplete: {core}"
    elif not shutil.which("git"):
        report["error"] = "git executable is required to verify the pinned submodule revision"
    else:
        revision = subprocess.run(
            ["git", "-C", str(core), "rev-parse", "HEAD"],
            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, check=False,
        )
        actual = revision.stdout.strip()
        report["actual_commit"] = actual
        if revision.returncode != 0 or actual != PINNED_CORE_COMMIT:
            report["error"] = f"pinned source mismatch: expected {PINNED_CORE_COMMIT}, got {actual or 'unavailable'}"
        elif not shutil.which("go"):
            report["error"] = "Go is required for the independent conformance suite; install Go and rerun"
        else:
            commands = [
                ("python_compile", [sys.executable, "-m", "compileall", "-q", "src", "mining", "tests"], core),
                ("python_unit_tests", [sys.executable, "-m", "unittest", "discover", "-s", "tests", "-p", "test_*.py", "-v"], core),
                ("bitcoin_reference_conformance", [sys.executable, "-m", "unittest", "tools.test_bitcoin_reference", "-v"], root),
                ("go_conformance", ["go", "test", "./..."], core / "conformance" / "go"),
                ("sha256d_bounded_benchmark", [sys.executable, "scripts/benchmark_sha256d.py", "--attempts", "100000", "--workers", "2", "--chunk-size", "10000"], core),
                ("hccgn_bounded_benchmark", [sys.executable, "scripts/benchmark_hccgn_work.py", "--attempts", "100000", "--start-nonce", "0"], core),
            ]
            for name, argv, cwd in commands:
                if name == "bitcoin_reference_conformance" and not (root / "tools" / "bitcoin_reference.py").is_file():
                    report["error"] = "Bitcoin reference verifier is missing from the integration workspace"
                    break
                if not cwd.is_dir():
                    report["error"] = f"required working directory missing for {name}: {cwd}"
                    break
                result = run_step(name, argv, cwd, args.timeout_seconds, log_dir)
                report["steps"].append(result)
                if result["status"] != "passed":
                    report["error"] = f"validation stopped at {name}: {result['status']}"
                    break
            else:
                report["status"] = "passed"

    report["finished_at"] = utc_now()
    report["duration_seconds"] = round(
        (datetime.fromisoformat(report["finished_at"]) - datetime.fromisoformat(report["started_at"])).total_seconds(), 3
    )
    report_path = log_dir / "report.json"
    temporary = report_path.with_suffix(".json.tmp")
    temporary.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    temporary.replace(report_path)
    report["report_sha256"] = sha256_file(report_path)
    print(f"REPORT: {report_path}")
    print(f"RESULT: {report['status'].upper()}")
    if report.get("error"):
        print(f"ERROR: {report['error']}")
    return 0 if report["status"] == "passed" else 1


if __name__ == "__main__":
    raise SystemExit(main())
