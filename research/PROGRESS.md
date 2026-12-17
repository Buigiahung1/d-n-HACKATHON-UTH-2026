# Research progress

Updated: 2026-12-13

## COMPLETED (static evidence)

- Read `MASTER_RESEARCH_PROMPT.md` supplied by user.
- Confirmed current workspace path and performed a read-only inventory.
- Confirmed the checked directory has no Git metadata (`git status` reports not
  a repository); cannot verify branch/diff or V1 immutability.
- Confirmed GPU device is RTX 4050 Laptop, 6141 MiB, currently idle. Python,
  CUDA/PyTorch environment is not verified; no environment changes made.
- Inspected QR UI path and Android dependency block: current QR result is
  manually assigned demo state; actual image/camera decoding and URL scoring
  are not evidenced.
- Added `research/00_full_system_audit.md`; prior URL/QR protocol and source
  catalog remain under `model/url_qr/`.

## NOT VERIFIED / BLOCKED

- Exact V1 model SHA-256 and test artifact consistency.
- Named research packages mentioned in prompt (not found by directory-name
  search; differently named equivalents possible).
- Runtime tests/build, Android camera decode, URL analysis, Zalo delivery and
  platform authorization.
- Permission/license verification and acquisition of new dataset files.

## Next actions

1. Preserve V1 and establish a versioned baseline/checksum record.
2. Audit candidate SMS/URL/QR datasets, provenance, license, and duplicate
   overlap; obtain data only when permitted and sized safely.
3. Freeze leakage-resistant splits before experiments.
4. Implement and test URL parsing/risk engine and actual QR decoding in
   isolated increments; no automatic URL visits.
5. Train only after data/split readiness, then write metrics from actual logs.
