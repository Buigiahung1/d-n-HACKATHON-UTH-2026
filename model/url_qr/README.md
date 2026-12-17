# URL/QR risk dataset — protocol v1

This is a separate task from SMS classification. Do not train this data with
`group_cv_v1` or describe SMS metrics as QR/URL detection metrics. Until a URL
has a positive threat-feed match or reviewed evidence, the safe result is
`unknown`, not `safe`.

## Collection and provenance

Collect URL records from dated exports/API responses of PhishTank and URLhaus
(malicious candidates), and Tranco domains (benign-domain candidates). These
sources are candidate sources, not ground truth: keep source, record ID,
retrieval timestamp, first-seen/last-seen timestamps, and label evidence. Obtain
and document each source's current terms before redistribution. Do not crawl,
open, or visit malicious URLs from a developer machine. Store URLs as defanged
strings (`hxxps://example[.]com/...`) or protect them as restricted data; never
render clickable links in reports.

For benign examples, a popular-domain list alone is insufficient. Sample
actual benign URLs from known, reviewed pages and include hard negatives
(legitimate login, payment, redirect and URL-shortener services). Label a URL
malicious only with dated feed evidence or independent human review; label
benign only with provenance/review. Conflicting or stale evidence is
`uncertain` and excluded from binary training, but retained for audit.

QR examples should be generated from the URL records and carry the same record
and group IDs. Add non-URL payloads and image-quality variants (rotation, blur,
low light, perspective) to evaluate decoding separately. Do not let variants
of one payload cross data splits. Keep images separate from model features;
QR decoding is an input-stage evaluation, not a phishing classifier.

## Record schema

`records.csv` uses `model/url_qr/records.schema.csv` as its header. One row is
one canonical URL or one QR image/payload observation. Required fields:

- `record_id`, `group_id`, `sample_type` (`url`, `qr_url`, `qr_non_url`),
  `payload_defanged`, `label` (`malicious`, `benign`, `uncertain`),
  `source`, `source_record_id`, `collected_at_utc`, `evidence`, `license`.
- `group_id` groups exact/near-duplicate URLs, registrable domain, redirect
  chain, campaign, and every QR rendering of that payload. Keep grouping
  conservative; document the grouping rule/version.
- Never store credentials, personal query parameters, live session tokens, or
  unredacted user-submitted QR contents in the public dataset.

## Split protocol (leakage-resistant)

1. Normalize and canonicalize, then deduplicate before splitting. Retain both
   raw restricted input and sanitized canonical form where permitted.
2. Group by campaign and registrable domain; all URL aliases, redirect
   variants, and QR renderings for a group stay together.
3. Freeze a chronological test set from the newest collection period. From
   older data, use grouped train/validation (approximately 70/15/15 overall
   is a starting point, not a requirement); stratify groups, not individual
   rows. If domain generalization is claimed, report a separate domain-heldout
   test as well as temporal test.
4. Fit vocabularies, feature selection, resampling, calibration and thresholds
   on train/validation only. Never use test to tune, deduplicate based on label,
   or choose a threshold. Record hashes and split manifest.
5. Do not count QR image variants or repeated URLs as independent samples in
   confidence intervals. Bootstrap by group/campaign.

## Evaluation

Report decoder exact-payload accuracy and decode-failure rate separately from
URL-classifier precision, recall, F1, PR-AUC, false-negative rate, false-
positive rate, coverage/unknown rate, and calibration. Include results by
source, time period, URL type, and group. Choose the operating threshold on
validation using an explicitly stated cost/recall constraint. A positive-feed
match is evidence of maliciousness; no match is not evidence of safety.

## Current status

The schema is a starter contract, not a populated dataset. No accuracy claim
is valid until independently labeled records, frozen splits, and evaluation
results exist. Keep SMS model reports separate.
