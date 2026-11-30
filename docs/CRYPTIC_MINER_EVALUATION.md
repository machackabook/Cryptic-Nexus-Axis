# CRYPTIC Miner Integration and Evidence Plan

## Decision

Integrate the CRYPTIC engine as a pinned Git submodule, not by copying selected files into the Android application. The submodule is pinned to upstream commit `c4708f92d8aa1489e78c2e75aebb26623de1df6c` in `Azazeleous/CRYPTIC`. This preserves provenance and makes the evaluated source reproducible.

The Android app remains the control-plane application. The Python mining core is a separate component and is not embedded in the Android UI.

## What the source actually contains

| Component | Function | Compatibility |
|---|---|---|
| `mining/miner.py` | Four-lane, finite-window single-SHA-256 reference miner | CRYPTIC reference profile; not Bitcoin SHA-256d |
| `src/mining/sha256d.py` | 80-byte header scanner using double SHA-256, little-endian nonce serialization, target comparison, bounded process workers, and independent candidate verification | Bitcoin-style SHA-256d correctness baseline; CPU reference, not ASIC firmware or a Stratum client |
| `src/consensus/hccgn_work.py` | Defines and verifies the custom HCCGN-WORK/1 profile | CRYPTIC-specific; not Bitcoin or RandomX |
| `src/mining/unified_engine.py` | Explicit profile router for SHA-256d, four-lane SHA-256, and HCCGN work | Useful orchestration layer; profiles remain distinct |
| `src/mining/pool_service.py` and related pool modules | Signed bounded jobs, authenticated worker binding, proof admission, and durable SQLite share records | CRYPTIC pool coordinator; not a public production pool or redeemable payout system |

## Branch review

- `main` is the integration baseline at the pinned commit above.
- `feat/miner-input-hardening-v1` is six commits ahead of the current upstream main and tightens boolean/type/range validation in the four-lane miner and scheduler. Review and port these checks as a separate hardening change; do not silently substitute that branch for the pinned baseline.
- `feat/hccgn-adaptive-miner-v1` is an older, diverged development line. Its SHA-256d scanner is represented in the current main source tree; the branch is not a clean merge target.
- `feat/unified-mining-engine-v1` and `feature/four-lane-mining-pq` are historical diverged lines, not direct merge candidates.
- `feat/independent-randomx-pool-miner-v1` has no unique commits relative to its merge base and does not supply a distinct RandomX engine in the inspected tree.

## External compatibility check

There is no universal best miner independent of proof-of-work algorithm and hardware. XMRig is a mature CPU/GPU miner for RandomX and other listed algorithms, but it does not implement HCCGN-WORK/1 or Bitcoin SHA-256d. The original `ckolivas/cgminer` repository is archived and targets FPGA/ASIC Bitcoin mining. Neither is a drop-in replacement for the CRYPTIC custom-chain engine.

## Integration additions on this branch

- `tools/cryptic_validation_supervisor.py` runs a fixed allow-list of compile, unit-test, Go conformance, and bounded local benchmark commands. It verifies the exact pinned submodule commit before running.
- Each step has an individual log, a timeout, and a structured JSON report. The supervisor stops on the first failed step and records the failure; it does not silently mark an incomplete run as successful.
- The GitHub Actions workflow verifies submodule identity before installing dependencies, runs the same supervisor, and uploads the evidence directory even when validation fails.
- Workflow concurrency prevents stale runs for the same ref from accumulating.

The supervisor is local validation tooling. It does not connect to a live pool, submit shares, configure wallets, move funds, or establish production readiness.

## Validation performed by this repository

The workflow is configured to run:

1. Python bytecode compilation.
2. The upstream Python unit-test suite.
3. Independent Go HCCGN conformance tests.
4. A bounded SHA-256d fixed-work benchmark.
5. A bounded HCCGN work benchmark.

Three workflow attempts (`46042592919`, `46163622258`, and `46163658641`) failed before any job steps ran. The latest raw job record reports `runner_id: 0`, an empty `runner_name`, and `steps: []`; the job logs endpoint has no log artifact. This is direct evidence that GitHub did not allocate a runner, not evidence of a miner test failure. The updated workflow improves validation and evidence capture once a runner is available, but cannot itself enable GitHub Actions or provision a runner. A passing result must come from a run that actually executes the steps.


## Bitcoin whitepaper reference-verification integration

The integration workspace now contains `tools/bitcoin_reference.py`,
`tools/bitcoin_miner_adapter.py`, and `tools/test_bitcoin_reference.py`. The
adapter invokes the pinned CRYPTIC SHA-256d finite-range scanner, then checks
each returned candidate independently through both CRYPTIC's full-header
verifier and the Bitcoin reference verifier. The supervisor runs the cross-check
and reference conformance tests as a distinct stage between the upstream Python
suite and Go conformance suite.

Implemented reference checks:

- Exact 80-byte Bitcoin block-header parsing and little-endian nonce/header fields.
- Compact `nBits` target decoding with negative, zero, overflow, and 256-bit bounds checks.
- SHA-256d header proof-of-work verification using Bitcoin's little-endian uint256 interpretation.
- Per-header chain-work calculation and parent-hash linkage checks.
- Merkle branch inclusion verification using internal-order 32-byte hashes.
- SPV-style inclusion plus confirmation-depth checks over a supplied PoW-linked header sequence.
- Nakamoto's Poisson attacker-success approximation and a bounded confirmation-depth solver.\n- A one-nonce Bitcoin genesis regression that cross-checks CRYPTIC's scanner and both independent verifiers.

The integration deliberately does not port the pasted pure-Python wallet/transaction
stack. Private-key generation, ECDSA signing, transaction broadcasting, wallet
management, payout handling, and live pool connectivity are outside this
reference-verification layer.

### Compatibility boundary

This module is a narrow, offline reference verifier—not a full Bitcoin node and
not a complete implementation of Bitcoin consensus. It does not validate
contextual difficulty retarget rules, median-time-past, future-time limits,
coinbase maturity, script execution, transaction serialization/validation,
mempool policy, or best-chain selection against competing network branches.
The supplied header sequence is checked for proof of work and parent linkage,
but the caller must establish the trusted checkpoint and compare competing
cumulative-work chains. Therefore its SPV result is an inclusion/confirmation
check under the supplied chain, not a stand-alone guarantee of mainnet payment
finality.

The CRYPTIC `sha256d-80-v1` scanner remains the bounded work-search component.
The new adapter now connects that scanner to the independent Bitcoin reference
checks for finite local ranges; it does not replace HCCGN-WORK/1 or four-lane SHA-256. All three
profiles remain explicitly separated.

## Acceptance gates

- All compile and test steps pass on the pinned commit.
- Candidate proofs are independently recomputed.
- Nonce scheduling and pool job boundaries remain bounded and non-overlapping.
- Pool tests cover issuer signatures, worker binding, revocation, replay rejection, durable share recording, and recovery.
- Benchmark comparisons use the same host, work range, and settings; report medians across repeated runs.
- No algorithm is called Bitcoin-compatible unless its serialization and double-SHA-256 target semantics match the Bitcoin header profile.
- No production or profitability claim is made from unit tests or a CI benchmark.

## Next integration stages

1. Obtain a runner-backed passing validation report.
2. Port the input-hardening delta only after reviewing its exact diff and tests.
3. Add a supervised service boundary and health/latency/resource telemetry around the core.
4. Build and test the Linux/Optiplex package independently of the Android app.
5. Only after those gates pass, design the sovereign OS integration and its rollback/recovery path.

## Source identity

- Upstream: https://github.com/Azazeleous/CRYPTIC
- Pinned commit: `c4708f92d8aa1489e78c2e75aebb26623de1df6c`
- Integration host: https://github.com/machackabook/Cryptic-Nexus-Axis
- Evaluation branch: `integration/cryptic-core-evaluation`
- This document records source inspection and a test plan; passing status must come from a linked CI run, not from this document alone.

---

The Architect / Nexus / Cryptic News LLC / Project: The Nexus Generation: GaiaSSoul / SERIES: The Nexus of Gaia / ID: 137451921129154222|040592|433855274
