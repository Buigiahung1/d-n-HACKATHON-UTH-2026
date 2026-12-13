"""Portable, local character model for the Zalo bot."""
from __future__ import annotations

from collections import Counter
import gzip
import hashlib
import json
import math
from pathlib import Path
import re
import sys
import unicodedata

ROOT = Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT / "engine/sms_core"))
from sms_preprocessing import preprocess_message

SCHEMA = "zalo-chat-char-lr-v2"
NGRAMS = (3, 4, 5)
MAX_INPUT = 10_000
ARTIFACT = "weights.json.gz"


def sha(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def normalized(text: str) -> str:
    if not isinstance(text, str) or len(text) > MAX_INPUT:
        raise ValueError("invalid text")
    clean = "".join(
        c for c in unicodedata.normalize("NFKC", text)
        if unicodedata.category(c) != "Cf"
    )
    clean = re.sub(r"\s+", " ", preprocess_message(clean).strip().lower())
    if not clean or len(clean) > MAX_INPUT:
        raise ValueError("empty or overlong text")
    return clean


class ChatModel:
    def __init__(self, folder: Path):
        manifest = json.loads((folder / "manifest.json").read_text(encoding="utf-8"))
        weights = folder / ARTIFACT
        if manifest["schema"] != SCHEMA or manifest["artifact_sha256"] != sha(weights):
            raise ValueError("invalid Zalo chat artifact")
        self.threshold = float(manifest["review_threshold"])
        if not 0 < self.threshold < 1:
            raise ValueError("invalid Zalo chat threshold")
        with gzip.open(weights, "rt", encoding="utf-8") as stream:
            values = json.load(stream)
        self.vocab = values["vocab"]
        self.intercept = float(values["intercept"])

    def score(self, text: str) -> float:
        grams = Counter(
            text[i:i + n] for n in NGRAMS for i in range(len(text) - n + 1)
            if text[i:i + n] in self.vocab
        )
        norm, dot = 0.0, 0.0
        for gram, count in grams.items():
            idf, weight = self.vocab[gram]
            magnitude = (1 + math.log(count)) * idf
            norm += magnitude * magnitude
            dot += magnitude * weight
        logit = self.intercept + (dot / math.sqrt(norm) if norm else 0.0)
        return 1 / (1 + math.exp(-logit)) if logit >= 0 else math.exp(logit) / (1 + math.exp(logit))
