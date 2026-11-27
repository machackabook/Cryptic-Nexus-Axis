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

## Validation performed by this repository

The workflow in `.github/workflows/cryptic-miner-validation.yml` checks out the pinned submodule and runs:

1. Python bytecode compilation.
2. The upstream Python unit-test suite.
3. Independent Go HCCGN conformance tests.
4. A bounded SHA-256d fixed-work benchmark.
5. A bounded HCCGN work benchmark.

These are local deterministic software tests and benchmarks. They do not connect to a live pool, submit shares, create wallets, move funds, or establish production readiness.

## Acceptance gates

- All compile and test steps pass on the pinned commit.
- Candidate proofs are independently recomputed.
- Nonce scheduling and pool job boundaries remain bounded and non-overlapping.
- Pool tests cover issuer signatures, worker binding, revocation, replay rejection, durable share recording, and recovery.
- Benchmark comparisons use the same host, work range, and settings; report medians across repeated runs.
- No algorithm is called Bitcoin-compatible unless its serialization and double-SHA-256 target semantics match the Bitcoin header profile.
- No production or profitability claim is made from unit tests or a CI benchmark.

## Next integration stages

1. Complete CI validation on this pinned source.
2. Port the input-hardening delta after reviewing its exact diff and tests.
3. Add a supervised service boundary and health/latency/resource telemetry around the core.
4. Build and test the Linux/Optiplex package independently of the Android app.
5. Only after those gates pass, design the sovereign OS integration and its rollback/recovery path.

## Source identity

- Upstream: https://github.com/Azazeleous/CRYPTIC
- Pinned commit: `c4708f92d8aa1489e78c2e75aebb26623de1df6c`
- Integration host: https://github.com/machackabook/Cryptic-Nexus-Axis
- This document records source inspection and a test plan; passing status must come from the linked CI run, not from this document alone.
