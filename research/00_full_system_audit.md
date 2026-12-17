# AntiScamUTH — preliminary system audit

Audit date: 2026-12-13. Scope: current opened directory only. This is a static,
read-only audit; no test/build/training jobs were run. `NOT VERIFIED` means no
direct execution or artifact evidence was collected.

## Workspace and integrity

- **PASS (location):** current working directory is
  `%USERPROFILE%/Downloads\d-n-HACKATHON-UTH-2026-duy-t-n (3)\d-n-HACKATHON-UTH-2026-duy-t-n`.
- **BLOCKED (Git provenance):** `git status --short` returned “not a git
  repository”. No branch/diff/history or V1 immutability check can be made.
- **NOT VERIFIED (Python environments):** no Python command path was returned
  by `Get-Command python`; prompt-referenced `.venv` and `.venv-dl` were not
  confirmed at repository root. Environment setup/installation was not attempted.
- **NOT VERIFIED (GPU):** `nvidia-smi` reports RTX 4050 Laptop GPU, 6141 MiB,
  0 MiB used at inspection. PyTorch/CUDA availability and GPU compatibility
  have not been checked in the project's Python environment.

## Repository inventory

- Present: Android app, Python API/model, iOS/web variants, Zalo integration,
  existing `model/group_cv_v1`, `model/data/processed`, and earlier
  `model/url_qr` protocol/schema.
- No directories matching the prompt's named DataKit, Char-CNN, Semantic V2,
  Optimized V2, Recall V3 packages were found in the recursive directory-name
  search. This does not rule out differently named code/artifacts.
- `model/data/processed` contains train.csv, validation.csv, quarantine CSV,
  manifest, and `.gitignore`; test.csv was not present in the inspected listing.
  Existing group-CV report states test metrics, but the audit has not verified
  test artifact/hash consistency.
- `model/group_cv_v1` file inventory and the previously documented V1 model
  SHA-256 were not fully verified in this pass. Preserve all existing artifacts.

## High-priority findings

### HIGH — QR flow presents mock results instead of decoding/scoring

Evidence: `app/src/main/java/com/uth/smsguard/UthApp.kt` lines 76-90 initialize
`qrOutcome` to `risk`; camera route changes outcome to risk and navigates to
result without camera frame decoding. Lines 413-414 expose buttons that set
`safe` and `risk` outcomes directly. `galleryPicker` callback only changes the
route when a URI is selected. `app/build.gradle.kts` has no CameraX, ML Kit, or
ZXing dependency in the inspected dependency block. Therefore camera/QR
decode, payload classification, and URL risk assessment are **NOT VERIFIED**
and the current visible flow is demo/mock behavior, not a real security scan.

### HIGH — URL-specific detector not evidenced

The earlier API implementation inspected is SMS-only (`/api/v1/analyze` and
batch); no URL analysis endpoint/model artifact was confirmed. Existing
`model/url_qr` contains research protocol/schema only. Do not label QR/link
results as AI-based or safe until a URL pipeline is implemented and evaluated.

### HIGH — no repository Git metadata

Without `.git`, cannot establish a clean baseline or ensure changes preserve
known V1 artifacts. Work so far has been additive documentation only.

## Other components

- **SMS model:** prior inspected report reports held-out test F1 0.9000,
  precision 0.8298, recall 0.9832 for `spam_or_scam`; this is not an independent
  re-evaluation in this audit. Label does not separate scam from ordinary spam.
- **API:** prior source inspection found Python `http.server` bound to
  `0.0.0.0`, wildcard CORS, and no visible authentication/rate limiting. This
  is a deployment risk if exposed beyond a controlled local demo. Review
  `api/server.py`; no live endpoint test performed.
- **Zalo:** integration source and bot config exist, but end-to-end delivery,
  platform-supported API status, authorization, secret handling, deduplication,
  and model wiring remain **NOT VERIFIED**.
- **iOS/web:** directories exist; build/run and parity remain **NOT VERIFIED**.

## Priority sequence

1. Recover/confirm intended Git checkout or snapshot strategy without resetting
   anything; fingerprint V1 artifacts and locked test before model work.
2. Audit source manifests/licenses/overlap; establish datasets and separate
   URL labels before training.
3. Implement URL parsing/risk analysis independent of QR decode; unknown must
   not be surfaced as safe.
4. Replace mock QR flow with actual decode and explicit payload preview; never
   auto-open decoded URLs. Parse VietQR separately and do not infer recipient
   safety from CRC.
5. Build group/domain/temporal evaluation and then train/evaluate candidate
   URL model. Keep SMS test sealed.
6. Verify Zalo delivery path and controls in a non-production sandbox.

This audit deliberately does not claim full pass, exact coverage, model
retraining, URL/QR detection, or production readiness.
