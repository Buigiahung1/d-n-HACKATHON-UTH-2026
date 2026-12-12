"""Canonical SMS preprocessing used by dataset preparation and inference ports.

Keep this module's behavior aligned with the Android implementation. The
comparison representation is deliberately separate from the training text.
"""

from __future__ import annotations

import re
import unicodedata


PREPROCESSING_SPEC_VERSION = "1.1.0"

_EMAIL_RE = re.compile(r"\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b", re.I)
_URL_RE = re.compile(r"(?i)\b(?:https?://|www\.)[^\s<>\"']+")
_SENSITIVE_URL_PARAM_RE = re.compile(
    r"(?i)([?&](?:token|otp|code|auth|authentication|phone|mobile|account|acct|email|password|secret|key|session|sid)[a-z0-9_-]*=)"
    r"([^&#\s]+)"
)
_OTP_RE = re.compile(
    r"(?i)(\b(?:mã|ma)?\s*otp\s*(?:là|la|:|=)?\s*)\d{4,8}\b"
)
_OTP_CONTEXT_RE = re.compile(
    r"(?i)(\b(?:mã|ma)\s*otp\b[^\n.]{0,80}?\s)\d{4,8}\b"
)
_VERIFICATION_CODE_CONTEXT_RE = re.compile(
    r"(?i)(\b(?:mã\s+xác\s+nhận|ma\s+xac\s+nhan|verification\s+code|"
    r"security\s+code|one[- ]time\s+password)\b[^\n.]{0,80}?\s)\d{4,8}\b"
)
_ACCOUNT_RE = re.compile(
    r"(?i)((?:\b(?:số|so)\s*(?:tài khoản|tai khoan|tk)|\bstk)\s*"
    r"(?:là|la|:|=)?\s*)\d{8,20}\b"
)
_PHONE_RE = re.compile(
    r"(?<!\d)(?:\+?84[\s.\-]?[35789]\d{2}[\s.\-]?\d{3}[\s.\-]?\d{3,4}"
    r"|0[35789]\d{2}[\s.\-]?\d{3}[\s.\-]?\d{3,4})(?!\d)"
)
_NUMBER_RE = re.compile(r"(?<![\w])\d+(?:[.,/]\d+)*(?![\w])")
_LONG_NUMERIC_IDENTIFIER_RE = re.compile(r"(?<![\w])\d{8,20}(?![\w])")


def _normalize_unicode_and_whitespace(value: str) -> str:
    value = unicodedata.normalize("NFC", value)
    value = value.replace("\r\n", "\n").replace("\r", "\n")
    lines = []
    for line in value.split("\n"):
        line = re.sub(r"[ \t\f\v]+", " ", line).strip()
        if line:
            lines.append(line)
    return "\n".join(lines)


def preprocess_message(value: str) -> str:
    """Return training/inference text with selected PII replaced by tokens."""
    text = _normalize_unicode_and_whitespace(value)
    text = _EMAIL_RE.sub("[EMAIL]", text)
    text = _SENSITIVE_URL_PARAM_RE.sub(lambda m: f"{m.group(1)}[URL_PARAM]", text)
    text = _ACCOUNT_RE.sub(lambda m: f"{m.group(1)}[BANK_ACC]", text)
    text = _VERIFICATION_CODE_CONTEXT_RE.sub(lambda m: f"{m.group(1)}[OTP]", text)
    text = _OTP_CONTEXT_RE.sub(lambda m: f"{m.group(1)}[OTP]", text)
    text = _PHONE_RE.sub("[PHONE]", text)
    text = _LONG_NUMERIC_IDENTIFIER_RE.sub("[NUMBER]", text)
    text = _OTP_RE.sub(lambda m: f"{m.group(1)}[OTP]", text)
    return _normalize_unicode_and_whitespace(text)


def comparison_text(value: str) -> str:
    """Return a separate key for duplicate/near-duplicate grouping."""
    text = preprocess_message(value).replace("\n", " ")
    text = _URL_RE.sub("[URL]", text)
    text = _NUMBER_RE.sub("[NUMBER]", text)
    return re.sub(r" +", " ", text).strip()


def char_5grams(value: str) -> set[str]:
    padded = f"  {value}  "
    return {padded[i : i + 5] for i in range(max(0, len(padded) - 4))}
