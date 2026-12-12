# AntiScamUTH Zalo LocalAI V2 — research bundle

## 1. Pham vi / scope
Standalone local AI suggestion engine for Vietnamese messages and URLs. Includes actual retrained SMS LR + Char-CNN, VNPhish scenario LR + Char-CNN, two exploratory accent-augmentation LR models, and PhishVN URL models (lexical LR, HistGradientBoosting, character TF-IDF LR; selected char LR). No Gemini, no cloud inference. No Zalo SDK, QR login, account control, automatic sending, external URL navigation or app modification. The account owner/connector must control consent, authentication and messages. The API deliberately returns `auto_send: false`; suggestions are not authorizations to send. This is research/shadow mode, not production scam detection.

## 2. Run on Windows (existing PyTorch environment)
Extract ZIP into project root; no original files overwritten (new folder `antiscamuth_zalo_ai_v2`). The package has trained weights; no need to retrain. In PowerShell:

```powershell
Set-Location -LiteralPath "C:\Users\ADMIN\Desktop\dự án\Hakathon-UTH-2026"
Expand-Archive -LiteralPath "$env:USERPROFILE\Downloads\AntiScamUTH-Zalo-LocalAI-V2.zip" -DestinationPath .
.\.venv-dl\Scripts\python.exe .\antiscamuth_zalo_ai_v2\test_local.py
.\.venv-dl\Scripts\python.exe .\antiscamuth_zalo_ai_v2\service.py --demo
```

Start API in a separate shell:

```powershell
$env:ANTISCAM_LOCAL_TOKEN = [guid]::NewGuid().ToString('N')
.\.venv-dl\Scripts\python.exe .\antiscamuth_zalo_ai_v2\service.py --port 8003
```

Use a different free port if 8003 is in use; do not stop the old service. Keep the token secret and set the same token securely in the connector process. Do not post tokens, sessions, QR login data, or private messages to logs. Inference requires Python plus compatible PyTorch for CNN; sklearn is not needed. A CPU build (Python 3.13.5, torch 2.10.0+cpu) was used here. Windows torch 2.9.1+cu128 is expected to load weights-only tensors, but not tested here. `--linear-only` is a degraded mode, not equivalent to full model configuration.

### API contract
- GET `/health`: actual model availability and version.
- POST `/analyze` with `Authorization: Bearer <token>`, JSON `{ "text": "..." }` (1–8000 chars).
- Returns `action`, `owner_warning`, `suggested_reply`, `auto_send`, `evidence`, `models`, `links_found`, `links_checked`, `links_omitted`, `limitations`.
- `REFUSE_SENSITIVE_REQUEST`: suggest refusal to disclose credentials; `VERIFY_PAYMENT`: request independent identity/transaction confirmation; `VERIFY_LINK_RISK`: URL model high signal; `VERIFY_LINK`: link/URI not verified; `VERIFY_MESSAGE`: scenario agreement; `REVIEW_SMS_SIGNAL`: weak screening or truncation; `REVIEW_SAFETY_WARNING`: warning language; `NO_FLAG`: no current flag, **not safe**.
- `elevated/review/no_model_flag` are model score categories, **not verified maliciousness or safety**. Missing/unsupported links are not safe. Scores are not calibrated probabilities.

Node.js connector example (not an actual Zalo integration):

```js
const r = await fetch('http://127.0.0.1:8003/analyze', {
  method: 'POST',
  headers: {'Content-Type': 'application/json', Authorization: `Bearer ${process.env.ANTISCAM_LOCAL_TOKEN}`},
  body: JSON.stringify({text: incomingText}),
  signal: AbortSignal.timeout(5000)
});
if (!r.ok) throw new Error('Analysis unavailable');
const result = await r.json();
// Show owner_warning privately; do not automatically send from this API.
// Require owner approval for suggested_reply until a narrow opt-in policy
// is independently validated on a consented test account.
```

Ignore self messages, deduplicate events, disable group replies by default, use a test account with consent, and never let incoming text trigger opening links, transfers, disclosure of credentials or actions. Verify Zalo SDK terms; personal-account unofficial API can cause lockout. Official bot API has different scope. This ZIP contains no QR/login connector.

## 3. Sources and licensing
- Vietnamese SMS Dataset: https://github.com/trannguyenthaituan251209/vietnamese_sms_dataset (CC BY 4.0 per source; real-life SMS as documented by authors). Binary `spam_or_scam` != fraud ground truth. Input from previously supplied `AntiScamUTH-Audit.zip`.
- VNPhish: https://huggingface.co/datasets/wikiepeidia/vnphish-dataset (Pham The Minh, USTH 2026 internship; CC BY-NC 4.0; synthetic four-class financial scenarios, source revision 06412ab3d6104d70eca6a692526ca57ec113a3f3). Noncommercial research only; check permission before commercial use or redistribution.
- PhishVN v3.1.1 (Nguyen Vu Thai, 2026-11-16, CC BY 4.0), dataset DOI https://doi.org/10.17632/b97hxbxtpd.5. See author CITATION and LICENSE in references/. Supplied outer archive includes dataset and results bundle; only open data CSVs used, not author joblib models or result predictions. No URL visited, no raw data or live phishing links repackaged. Source records are not necessarily current or independently verified fraud; source bias, label noise and undated negatives remain.
- Public Suffix List: local bundled snapshot from system IO::Socket::SSL::PublicSuffix distribution, MPL-2.0, https://publicsuffix.org/list/public_suffix_list.dat . Version date not available; SHA-256 recorded, may differ from current PSL. Used only offline for grouping and bare domain extraction. No network refresh.

## 4. Research protocol and results
Read `research/REPORT.md` and machine-readable `models/*report.json`, frozen policies, training logs, robustness results and tests. SMS official old test not read; source known validation already used in previous experiments. VNPhish official synthetic test scored after baseline freeze, followed by secondary near-duplicate audit. URL official test scored after candidate and threshold freeze; test metadata used for structural cross-split audit only. No train on test. After baseline, orthography-augmented candidates were trained on fit-only variants; official tests not re-opened for these models; no independent score claimed for the new supplementary layer. The end-to-end hybrid policy has only fixture testing, not held-out Zalo evaluation.

All preprocessing and vectorizer vocabulary fitted on fit only, except label-independent grouping and audit. LR C candidates selected on grouped development; CNN dropout .25, weighted CE, AdamW, gradient clipping, early stopping with patience 3, maximum 12 epochs, seed 42. URL core gold/silver only; official train divided into fit and internal grouped development. Compare LR lexical, histogram gradient boosting, char TF-IDF LR, fixed mean score; choose high threshold under dev FPR constraint. Source test shows substantial recall loss, so **all detected URLs remain unverified even with low score**. No model claims 95% on Zalo. Calibration, real user privacy-consented corpus, prospective test, cross-campaign near-duplicate URL audit, independent adversarial evaluation, actual Zalo integration and PhoBERT remain incomplete. The URL model cannot detect malware files or prove the safety of a website. It does not resolve redirects, check content, or use live reputation.

## 5. Reproduce (optional, not needed to run)
Use the exact original archives, not new data. Install missing numpy/sklearn in an isolated training environment without replacing existing torch. `requirements-train.txt` gives compatible ranges; exact training versions are in reports, different versions can change results. CPU only, two threads. Reproduction repeats the fixed protocol; do not use the final test for iterative model selection.

```powershell
.\.venv-dl\Scripts\python.exe .\antiscamuth_zalo_ai_v2\train_all.py --text-archive 'C:\path\AntiScamUTH-Audit.zip' --url-archive 'C:\path\PhishVN A Time-Stamped Vietnamese URL Phishing Dat.zip' --output .\zalo_v2_reproduced
```

Choose a new output directory. To use new weights, `service.py --models .\zalo_v2_reproduced --port 8003`. The orchestrator runs the same individual trainers sequentially; each trainer was executed here, orchestrator itself not run end-to-end a second time to avoid unnecessary retraining. The archive does not contain raw SMS/URLs; you need original inputs to reproduce. Keep them offline and out of Git.
