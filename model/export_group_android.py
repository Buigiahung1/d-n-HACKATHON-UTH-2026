"""Export Android assets and verify sparse scoring against sklearn."""
import gzip
import json
import math
from collections import Counter

import joblib
import numpy as np

import run_baseline as base
from sms_preprocessing import preprocess_message
from train_group_cv import OUT


def portable_score(text, asset):
    # sklearn char analyzer compresses runs of two or more whitespace chars.
    import re
    text = re.sub(r"\s\s+", " ", text.lower())
    counts = Counter(text[i:i+n] for n in range(asset["min_n"],6)
                     for i in range(len(text)-n+1))
    norm2 = dot = 0.
    for gram,count in counts.items():
        pair = asset["features"].get(gram)
        if pair is not None:
            idf, coef = pair
            v = (1 + math.log(count))*idf
            norm2 += v*v
            dot += v*coef
    z = asset["intercept"] + (dot/math.sqrt(norm2) if norm2 else 0.)
    return 1/(1+math.exp(-z))


def main():
    lock = json.loads((OUT/"results.json").read_text(encoding="utf8"))
    if base.sha256_file(OUT/"model.joblib") != lock["model_sha256"]:
        raise ValueError("Model hash mismatch")
    bundle = joblib.load(OUT/"model.joblib")
    pipeline = bundle["pipeline"]
    tf, lr = pipeline.named_steps.values()
    idfs = tf.idf_
    asset = dict(preprocessing=lock["preprocessing"], threshold=bundle["threshold"],
                 model_sha256=lock["model_sha256"], min_n=tf.ngram_range[0], max_n=5,
                 intercept=lr.intercept_[0], features={g:[idfs[i],lr.coef_[0,i]] for g,i in tf.vocabulary_.items()})
    packed = gzip.compress(json.dumps(asset,ensure_ascii=False,separators=(",",":")).encode(),mtime=0)
    decoded = json.loads(gzip.decompress(packed))
    texts = [r["text"] for r in base.load_split(base.VALIDATION_PATH)]
    got = np.array([portable_score(t,decoded) for t in texts])
    expected = pipeline.predict_proba(texts)[:,1]
    if not np.allclose(got,expected,rtol=0,atol=1e-12) or not np.array_equal(got>=asset["threshold"],expected>=asset["threshold"]):
        raise ValueError("Export parity failed")
    (OUT/"android_weights.json.gz").write_bytes(packed)
    cases = []
    for raw in ("", "Không gửi OTP 123456 cho bất kỳ ai", "Xin cha\u0300o  bạn!\r\n🙂", "Your verification code is 654321"):
        text = preprocess_message(raw)
        p = portable_score(text,decoded)
        cases.append(dict(raw=raw,text=text,probability=p,label=int(p>=asset["threshold"])))
    (OUT/"android_fixtures.json").write_text(json.dumps(cases,ensure_ascii=False,indent=2),encoding="utf8")
    print(len(texts),len(packed),float(np.max(abs(got-expected))))


if __name__ == "__main__":
    main()
