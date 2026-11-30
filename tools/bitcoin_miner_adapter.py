"""Bounded offline adapter joining CRYPTIC SHA-256d scanning to Bitcoin checks.

The scanner is the existing CRYPTIC implementation. Every returned candidate
is checked twice: by CRYPTIC's independent full-header verifier and by the
Bitcoin reference verifier. No networking, wallet, payout, or pool code exists
in this adapter.
"""
from __future__ import annotations

import sys
from pathlib import Path
from typing import Any

CORE_PATH = Path(__file__).resolve().parents[1] / "vendor" / "cryptic-core"
MAX_ATTEMPTS = 1_000_000
MAX_WORKERS = 4
MAX_CHUNK_SIZE = 100_000


class AdapterError(ValueError):
    pass


def _load_cryptic_scanner():
    if not (CORE_PATH / "src" / "mining" / "sha256d.py").is_file():
        raise AdapterError(f"pinned CRYPTIC core not found: {CORE_PATH}")
    core = str(CORE_PATH)
    if core not in sys.path:
        sys.path.insert(0, core)
    from src.mining.sha256d import scan_nonce_range, verify_candidate
    return scan_nonce_range, verify_candidate


def scan_and_verify(
    header: bytes,
    *,
    start_nonce: int,
    stop_nonce: int,
    workers: int = 1,
    chunk_size: int = 10_000,
) -> dict[str, Any]:
    """Run one bounded local nonce interval and independently verify results."""
    from tools.bitcoin_reference import (
        BitcoinHeader,
        compact_to_target,
        verify_header_pow,
    )

    if not isinstance(header, bytes) or len(header) != 80:
        raise AdapterError("header_must_be_exactly_80_bytes")
    for name, value in (("start_nonce", start_nonce), ("stop_nonce", stop_nonce),
                        ("workers", workers), ("chunk_size", chunk_size)):
        if isinstance(value, bool) or not isinstance(value, int):
            raise AdapterError(f"{name}_must_be_integer")
    if not (0 <= start_nonce <= stop_nonce <= (1 << 32)):
        raise AdapterError("nonce_range_invalid")
    if stop_nonce - start_nonce > MAX_ATTEMPTS:
        raise AdapterError("attempt_limit_exceeded")
    if not 1 <= workers <= MAX_WORKERS:
        raise AdapterError("worker_limit_exceeded")
    if not 1 <= chunk_size <= MAX_CHUNK_SIZE:
        raise AdapterError("chunk_size_out_of_bounds")

    parsed = BitcoinHeader.parse(header)
    target = compact_to_target(parsed.bits)
    scan_nonce_range, verify_candidate = _load_cryptic_scanner()
    result = scan_nonce_range(
        header,
        target,
        start_nonce,
        stop_nonce,
        workers=workers,
        chunk_size=chunk_size,
        optimized=True,
    )

    checks = []
    for candidate in result.candidates:
        core_ok = verify_candidate(header, candidate, target)
        mutable = bytearray(header)
        mutable[76:80] = candidate.nonce.to_bytes(4, "little")
        reference_ok = verify_header_pow(bytes(mutable))
        checks.append({
            "nonce": candidate.nonce,
            "digest_hex": candidate.digest_hex,
            "cryptic_verifier": bool(core_ok),
            "bitcoin_reference_verifier": bool(reference_ok),
            "verified": bool(core_ok and reference_ok),
        })

    return {
        "schema": "CRYPTIC-BITCOIN-REFERENCE-RECEIPT/1",
        "profile_id": "sha256d-80-v1",
        "scope": "bounded_offline_nonce_interval",
        "target": target,
        "start_nonce": start_nonce,
        "stop_nonce": stop_nonce,
        "attempts": result.attempts,
        "elapsed_seconds": result.elapsed_seconds,
        "hashes_per_second": result.hashes_per_second,
        "workers": result.workers,
        "candidate_checks": checks,
        "all_candidates_verified": all(item["verified"] for item in checks),
        "candidate_count": len(checks),
    }
