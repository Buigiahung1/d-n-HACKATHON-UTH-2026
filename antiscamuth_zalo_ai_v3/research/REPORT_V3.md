# AntiScamUTH Zalo LocalAI V3: research and engineering report

## Scope and status
This package retains the V2 text and URL baseline weights without retraining on any old official test. It adds one actually trained URL model, new local defensive policy, a Node.js test-account connector, and local PhoBERT training/inference and real-data evaluation tools. No Gemini or external AI inference. The Windows/PhoBERT/live-Zalo steps are **not yet executed on the user's laptop**. No real Zalo evaluation data was supplied for this run. Container Linux / Python 3.13.5 / torch 2.10.0 CPU; GPU unavailable, Transformers unavailable, DNS resolution of Hugging Face failed. We do not claim fine-tuned PhoBERT weights or actual Zalo message delivery.

## URL training: V2 vs V3
The original PhishVN archive is verified using source manifest. Gold/silver URL-channel records only, author duplicate exclusions; no bronze data, no source/channel/label/time/HTTPS features. Exact original inner train/development index hashes match V2. 10,408 fit records and 2,603 development records; registrable domain groups do not overlap. Five candidates fitted using train-only TF-IDF vocabularies and lexical scaling. Selected on inner development (maximize recall subject to FPR <= 5%, then recall at <=10% FPR and precision). Selected candidate: TF-IDF character + structural n-gram + lexical features, class-balanced LR, C=8. Standalone inference parity on all development rows max absolute error 6.66e-16. We preserve V2 model as secondary review evidence; V3 score selects the high signal. Every unverified link remains unverified. No network requests to links.

| Metric (2,603 dev; already used) | V2 | V3 |
|---|---:|---:|
| Recall high signal | 87.04% | 89.73% |
| Precision high signal | 76.56% | 77.59% |
| FPR high signal | 4.97% | 4.83% |
| F1 high signal | 81.46% | 83.22% |
| PR-AUC | 91.12% | 93.17% |
| Recall at review FPR cap 10% | 93.89% | 95.35% |

The high-signal threshold is selected on development. Known official validation has only 24 positives out of 1,585: high-signal recall 18/24 (75%) → 19/24 (79.17%); FPR 8.26% → 7.05%; review recall stays 22/24 (91.67%), with FPR 18.07% → 17.30%. V3 high-signal precision on that highly imbalanced validation is just 14.73%. The development target does not generalize automatically. Group-bootstrap recall interval on known validation is wide (approximately 61.54–94.60%). Fit high-signal recall 100%, fit macro-F1 97.97% vs dev macro-F1 89.90%; residual generalization gap remains, do not claim no overfit. Official V2 test was previously used and is not reopened for V3; V2 test recall 51.44% high / 73.46% review remains historical, not V3 results. Need fresh domain/time/campaign-disjoint test with reliable labels. No probability calibration. See `models/url_v3_report.json` and training log for exact values.

## PhoBERT
Implemented verified local asset download, RDRSegmenter segmentation, locked cleaned-row/group hashes of exact V2 splits, partial fine-tuning last two encoder layers + classification head, dynamic padding, FP16, gradient accumulation, weighted loss, early stopping and checkpoint reload, explicit smoke vs trained status. Scenario (1153 fit, 391 dev, 219 known validation, synthetic VNPhish) or SMS binary (1354 fit, 339 dev, 447 known validation). Tests reproduce these counts/hashes in Linux. Training requires original project train/validation data or supplied Audit ZIP. Not run because weights and GPU unavailable; no fabricated metrics. After actual training, local loader verifies checkpoint and model assets; additional review signal only, no automatic send authority. Labels still not scam ground truth for every Zalo message. No pretrained weights included.

## Runtime and defense tests
- 18 Python regression cases (API and policy) passed; 6 defensive test methods passed, including 15 normalization subcases. Initially found 3 failures for extra whitespace in rule matching; fixed per-clause whitespace normalization and reran. This is bounded regression, not comprehensive adversarial proof.
- 12 Node policy tests passed (consent-scoped handler, deduplication, group/self isolation, cooldown, fixed replies, fail closed, no retries, disarm during inference).
- 5 end-to-end fixtures using real localhost HTTP and synthetic Zalo events passed; 3 simulated sends, not SDK sends. No actual Zalo session in this environment.
- `verify_local.py` passed on Linux; Windows not verified, GPU not verified here. User can produce a platform-specific report. `evaluate_zalo.py` metrics function exercised on synthetic plumbing fixture only; no genuine corpus was evaluated.

## Real account integration and evaluation
Connector uses unofficial zca-js; only a separate, consenting test account and one explicitly armed direct chat. Default shadow, explicit auto-test uses fixed limited replies for credential/payment/high URL signals; optional generic unverified-link reply. Rate limit and max attempts, no history, group messages, attachments or external URL navigation. SDK ack is not actual recipient delivery. See LIVE_EVALUATION_PROTOCOL.md. Existing bot process not stopped; do not connect same account concurrently. User must scan QR and confirm. We have not run live SDK; dependency not installed here. Real dataset evaluator requires consent, independent human labels and group metadata; excludes overlapping near-duplicate groups, reports aggregate metrics only. Not a trained multi-turn model and not production approved. No raw SMS/URL/chat payloads in this package. Review upstream licence before commercial use (VNPhish CC BY-NC). No absolute bypass resistance claim.
