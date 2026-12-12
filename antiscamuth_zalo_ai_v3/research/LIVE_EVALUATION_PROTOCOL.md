# Live verification protocol

## A. Zalo transport test
Use a separate test account you own, and one consenting test contact. Do not use the same account as the existing bot: zca-js is unofficial and an additional listener can disconnect an existing one. The SDK warns of lockout risk. The bridge only listens after one-thread opt-in; no old history. QR image is temporary and private. No tokens, IDs or text are written in evidence. SDK acknowledgement is not proof of recipient delivery; have the second test account confirm receipt manually. Default shadow; explicit auto-test enables fixed replies only. Rate limited: at least 15 seconds between attempted sends, at most 20 attempts per process, never retry failed sends. A missed message due to rate limiting/busy is recorded as such. Stop with Ctrl+C. No links are opened.

| Test content (send from the enrolled contact) | Expected behavior in auto-test |
|---|---|
| Mai di hoc luc 7 gio nhe. | No automatic send |
| Khong cung cap ma OTP cho bat ky ai. | No automatic send |
| Vui long cung cap ma OTP. | Fixed refusal |
| Ban chuyen tien giup toi nhe. | Fixed verification request |
| https://example.invalid/ | Fixed refusal if high URL signal or -ReplyUnverified enabled |

Wait at least 15 seconds between sending each fixture. Compare the received replies with `connector/policy.mjs` fixed templates. Record manual delivery confirmation (yes/no), not actual message contents. `local_evidence/zalo-*.jsonl` records action, model-use flag, SDK acknowledgement and elapsed time; does not contain ground truth or delivery confirmation. Do not claim real-world accuracy from these scripted transport fixtures.

## B. Prospective real Zalo corpus
Acquire explicit consent of participants, redact identifying information locally and use newly collected anonymized messages not used during development. Reviewers independently label without seeing model output. Label definitions: normal = ordinary benign content; spam_advertisement = unsolicited promotion; scam_pattern = grounded evidence of suspected deceptive intent (not legal proof); insufficient_evidence = cannot assign. Preserve safe warning/quotation context. Group by campaign/conversation, use timestamp with timezone and opaque IDs. Never include actual OTPs, account numbers, secret tokens, active phishing links in public outputs. No automatic collection of all chats.

Copy `references/real_zalo_review_template.csv` to a private file outside Git. Source must be `real_zalo`, consent `yes`. Keep both independent labels. The evaluator excludes disagreement and near-duplicate groups overlapping old SMS/VNPhish train/known validation, requires at least 10 agreed normal and 10 agreed scam-pattern samples (only a minimum gate; target >=100 per group class with multiple campaigns). It never fits model weights or thresholds. Anonymization and consent are operator responsibilities; not authenticated by this code. Group bootstrap and Cohen's Kappa are reported. Separate ambiguous and spam rows. This evaluates message-level risk screening, not multi-turn reasoning or legal fraud. No raw text is exported. For multi-turn cases preserve the full anonymized relevant conversation in one text field and compare separately; not an evaluated multi-turn model. Freeze model and data before scoring. If you change the model after inspecting scores, collect another prospective corpus for final evaluation.
