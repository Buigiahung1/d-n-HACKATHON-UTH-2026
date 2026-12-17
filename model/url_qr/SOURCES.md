# Curated data sources for URL / QR research

Checked 2026-12-13. These are candidate data sources, not interchangeable
ground truth. Record the exact version, retrieval date, license/terms and hashes
for every acquired file. Do not fetch or visit the malicious URLs themselves.

## Recommended primary feeds

| Use | Source | What it provides | Important caveat |
|---|---|---|---|
| Malicious phishing URL candidates | [PhishTank developer database](https://phishtank.org/developer_info.php) | Verified phishing database in downloadable formats, updated hourly; requires application key | Labels are phishing confirmations at a point in time; not all URLs are live or suitable to visit. Review current terms and preserve `verified`/submission timestamps. |
| Malware distribution URL candidates | [URLhaus Community API](https://urlhaus.abuse.ch/api/) | Dated malware URL records and CSV/JSON dumps; requires Auth-Key | URLhaus is focused on malware distribution, not all credential phishing. Do not treat every record as phishing. Dumps change frequently; respect fair-use/API cadence and current policy. |
| Benign domain candidates | [Tranco research list](https://tranco-list.eu/) | Reproducible ranked domain lists with list IDs | Popular domains are only candidate benign *domains*, not a verified benign URL corpus. Add reviewed real URLs and hard negatives; avoid the easy “top sites vs phishing” shortcut. |

## QR research benchmarks

| Source | Potential use | Caveat |
|---|---|---|
| [CIC-Trap4Phish (CIC/UNB)](https://www.unb.ca/cic/datasets/trap4phish2025.html) | QR/quishing and multi-format benchmark; the page describes a QR subset generated from malicious/benign URLs | Benchmark page describes a large generated set. Verify download availability, paper/version, split construction, license and duplicate/campaign leakage before using. Generated image count is not the same as independent URL count. |
| [Mendeley: 1,000 malicious/benign QR images](https://data.mendeley.com/datasets/cmhh7744sp/1) | Small starter benchmark for decoder/image pipeline and reproducibility | Publisher description claims CC BY 4.0 and threat-feed sourced malicious URLs; independently audit labels, URL/domain duplicates, collection dates and leakage. Not sufficient as the only final test. |
| [Quishing mobile-scanner empirical study dataset](https://github.com/Hyphen-14/quishing-scanner-empirical-study-dataset) | Evaluate QR scanner warnings, including a claimed zero-day setup | Research artifact; audit protocol and label evidence. Do not assume its zero-day/benign claims generalize to the project population. |

## Suggested acquisition order

1. Request/download a dated PhishTank export and URLhaus export using their
   official mechanisms; store raw files outside source control. Keep only
   metadata plus defanged URL in any shareable research copy.
2. Download a dated Tranco list and sample candidate domains for human review;
   augment with a small, manually reviewed set of ordinary URL types (login,
   payment, redirect, shortener, campus and government) where collection is
   permitted. A ranked-domain membership alone is not a definitive benign URL
   label.
3. Obtain the QR benchmarks above only after auditing their dataset cards,
   licenses and split design. Decode offline in a sandbox; link every QR image
   to its underlying URL record and `group_id`.
4. Build an internal, consented Vietnamese QR/link set from user-submitted or
   public campaign artifacts. Redact PII and retain source/evidence/date. Do
   not open submitted destinations.

## Evidence grading

- `feed_confirmed`: a dated, verified source record supports malicious label.
- `reviewed_benign`: provenance and independent human review support benign.
- `uncertain`: conflicting, stale, unverified or insufficient evidence; retain
  for audit, exclude from supervised binary training.

URLhaus is a malware URL feed and PhishTank is a phishing feed: keep source
labels/task definitions distinct. For an app warning, combine exact threat
feed matches with URL lexical/host features and an `unknown` outcome. A feed
non-match must never be described as proof that the destination is safe.
