"""Offline Bitcoin-whitepaper reference verifiers for CRYPTIC receipts.

Scope: canonical 80-byte header parsing, compact-target decoding, SHA-256d
proof verification, chain-work accounting, Merkle inclusion, and SPV-style
confirmation checks. This module deliberately does not create keys, sign or
broadcast transactions, connect to pools, or run an open-ended miner.

This is a reference/conformance layer, not a complete Bitcoin consensus node:
it does not implement contextual difficulty retargets, script validation,
transaction serialization, mempool policy, or full-node chain selection.
"""
from __future__ import annotations

import hashlib
import math
import struct
from dataclasses import dataclass
from typing import Iterable, Sequence

UINT256_MAX = (1 << 256) - 1
HEADER_SIZE = 80
ZERO_HASH = b"\x00" * 32


class BitcoinReferenceError(ValueError):
    """Invalid Bitcoin reference input."""


def sha256d(data: bytes) -> bytes:
    if not isinstance(data, bytes):
        raise TypeError("data_must_be_bytes")
    return hashlib.sha256(hashlib.sha256(data).digest()).digest()


@dataclass(frozen=True)
class BitcoinHeader:
    raw: bytes
    version: int
    previous_block: bytes
    merkle_root: bytes
    timestamp: int
    bits: int
    nonce: int

    @classmethod
    def parse(cls, raw: bytes) -> "BitcoinHeader":
        if not isinstance(raw, bytes) or len(raw) != HEADER_SIZE:
            raise BitcoinReferenceError("header_must_be_exactly_80_bytes")
        version, = struct.unpack_from("<I", raw, 0)
        timestamp, bits, nonce = struct.unpack_from("<III", raw, 68)
        return cls(
            raw=raw,
            version=version,
            previous_block=raw[4:36],
            merkle_root=raw[36:68],
            timestamp=timestamp,
            bits=bits,
            nonce=nonce,
        )

    @property
    def digest(self) -> bytes:
        return sha256d(self.raw)

    @property
    def hash_value(self) -> int:
        # Bitcoin interprets the serialized digest as a little-endian uint256.
        return int.from_bytes(self.digest, "little")


def compact_to_target(bits: int) -> int:
    """Decode Bitcoin nBits, rejecting negative, zero, and >256-bit targets."""
    if isinstance(bits, bool) or not isinstance(bits, int) or not 0 <= bits <= 0xFFFFFFFF:
        raise BitcoinReferenceError("compact_bits_out_of_range")
    size = bits >> 24
    word = bits & 0x007FFFFF
    negative = word != 0 and (bits & 0x00800000) != 0
    overflow = word != 0 and (
        size > 34 or (word > 0xFF and size > 33) or (word > 0xFFFF and size > 32)
    )
    if negative:
        raise BitcoinReferenceError("negative_compact_target")
    if overflow:
        raise BitcoinReferenceError("compact_target_overflow")
    target = word >> (8 * (3 - size)) if size <= 3 else word << (8 * (size - 3))
    if target <= 0 or target > UINT256_MAX:
        raise BitcoinReferenceError("compact_target_invalid")
    return target


def block_work(target: int) -> int:
    if isinstance(target, bool) or not isinstance(target, int) or not 1 <= target <= UINT256_MAX:
        raise BitcoinReferenceError("target_out_of_range")
    return (1 << 256) // (target + 1)


def verify_header_pow(header: BitcoinHeader | bytes, *, pow_limit: int | None = None) -> bool:
    parsed = BitcoinHeader.parse(header) if isinstance(header, bytes) else BitcoinHeader.parse(header.raw) if isinstance(header, BitcoinHeader) else header
    if not isinstance(parsed, BitcoinHeader):
        raise TypeError("header_must_be_bytes_or_BitcoinHeader")
    try:
        target = compact_to_target(parsed.bits)
    except BitcoinReferenceError:
        return False
    if pow_limit is not None and target > pow_limit:
        return False
    return parsed.hash_value <= target


def verify_merkle_branch(
    txid: bytes,
    branch: Sequence[tuple[bytes, bool]],
    expected_root: bytes,
) -> bool:
    """Verify a branch; bool is True when the sibling is on the left.

    Hashes are supplied in Bitcoin's internal 32-byte order, not display hex.
    """
    if not isinstance(txid, bytes) or len(txid) != 32:
        return False
    if not isinstance(expected_root, bytes) or len(expected_root) != 32:
        return False
    current = txid
    for sibling, sibling_is_left in branch:
        if not isinstance(sibling, bytes) or len(sibling) != 32 or not isinstance(sibling_is_left, bool):
            return False
        current = sha256d(sibling + current if sibling_is_left else current + sibling)
    return current == expected_root


@dataclass(frozen=True)
class ChainWorkResult:
    valid: bool
    cumulative_work: int
    headers_checked: int
    reason: str


def verify_header_chain(headers: Sequence[BitcoinHeader | bytes]) -> ChainWorkResult:
    """Verify PoW and parent linkage for a supplied header sequence.

    Contextual retarget rules and comparison against competing network branches
    are intentionally outside this narrow reference verifier.
    """
    if not headers:
        return ChainWorkResult(False, 0, 0, "empty_header_chain")
    parsed: list[BitcoinHeader] = []
    total_work = 0
    for index, item in enumerate(headers):
        try:
            header = BitcoinHeader.parse(item) if isinstance(item, bytes) else BitcoinHeader.parse(item.raw) if isinstance(item, BitcoinHeader) else item
            if not isinstance(header, BitcoinHeader):
                return ChainWorkResult(False, total_work, index, "invalid_header_type")
            target = compact_to_target(header.bits)
            if header.hash_value > target:
                return ChainWorkResult(False, total_work, index + 1, "proof_of_work_invalid")
            if index and header.previous_block != parsed[-1].digest:
                return ChainWorkResult(False, total_work, index + 1, "parent_link_invalid")
            parsed.append(header)
            total_work += block_work(target)
        except (BitcoinReferenceError, TypeError, ValueError):
            return ChainWorkResult(False, total_work, index + 1, "header_encoding_invalid")
    return ChainWorkResult(True, total_work, len(parsed), "valid_pow_linked_header_sequence")


def verify_spv_inclusion(
    headers: Sequence[BitcoinHeader | bytes],
    block_height: int,
    txid: bytes,
    branch: Sequence[tuple[bytes, bool]],
    *,
    min_confirmations: int = 6,
) -> bool:
    if isinstance(block_height, bool) or not isinstance(block_height, int):
        return False
    if isinstance(min_confirmations, bool) or not isinstance(min_confirmations, int) or min_confirmations < 1:
        return False
    if not 0 <= block_height < len(headers):
        return False
    chain = verify_header_chain(headers)
    if not chain.valid:
        return False
    confirmations = len(headers) - block_height
    if confirmations < min_confirmations:
        return False
    target_header = headers[block_height]
    parsed = BitcoinHeader.parse(target_header) if isinstance(target_header, bytes) else BitcoinHeader.parse(target_header.raw)
    return verify_merkle_branch(txid, branch, parsed.merkle_root)


def attacker_success_probability(q: float, confirmations: int) -> float:
    """Nakamoto's Poisson approximation; q is attacker hash fraction."""
    if isinstance(q, bool) or not isinstance(q, (int, float)) or not math.isfinite(q) or not 0 <= q < 1:
        raise BitcoinReferenceError("attacker_fraction_must_be_in_[0,1)")
    if isinstance(confirmations, bool) or not isinstance(confirmations, int) or confirmations < 0:
        raise BitcoinReferenceError("confirmations_must_be_nonnegative_integer")
    if q == 0:
        return 0.0
    p = 1.0 - q
    if q >= p:
        return 1.0
    lam = confirmations * (q / p)
    cumulative = 0.0
    poisson = math.exp(-lam)
    for k in range(confirmations + 1):
        if k:
            poisson *= lam / k
        cumulative += poisson * (1.0 - (q / p) ** (confirmations - k))
    return min(1.0, max(0.0, 1.0 - cumulative))


def required_confirmations(q: float, max_risk: float = 0.001, *, maximum: int = 100_000) -> int:
    if isinstance(max_risk, bool) or not isinstance(max_risk, (int, float)) or not math.isfinite(max_risk) or not 0 < max_risk < 1:
        raise BitcoinReferenceError("max_risk_must_be_between_0_and_1")
    if isinstance(maximum, bool) or not isinstance(maximum, int) or maximum < 0:
        raise BitcoinReferenceError("maximum_must_be_nonnegative_integer")
    for depth in range(maximum + 1):
        if attacker_success_probability(q, depth) < max_risk:
            return depth
    raise BitcoinReferenceError("confirmation_search_limit_reached")
