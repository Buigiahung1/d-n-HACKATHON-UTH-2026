"""Export the frozen V4 linear experts and Python parity fixtures for Android."""
import gzip
import json
from pathlib import Path
import joblib
import numpy as np
from prepare import DomainGroups, normalized_url
from train_url import ROOT, sha256
from url_v2_shape import shape_outputs


def main():
    folder = ROOT / "trained/url_v4"
    lock = json.loads((folder / "model_lock.json").read_text())
    if sha256(folder / "url_v4.joblib") != lock["model_sha256"]:
        raise ValueError("Frozen V4 checksum mismatch")
    models = joblib.load(folder / "url_v4.joblib")
    out = {"format": "url-v4-linear-1", "model_sha256": lock["model_sha256"], "experts": {}}
    for name, m in models.items():
        weights = m["estimator"].coef_[0]
        offset = 0
        expert = {}
        for key in ("host", "text"):
            v = m[key]
            size = len(v.vocabulary_)
            expert[key] = {term: [float(v.idf_[i]), float(weights[offset + i])]
                           for term, i in v.vocabulary_.items()}
            offset += size
        expert.update(intercept=float(m["estimator"].intercept_[0]), review=m["review"], strong=m["strong"],
                      numeric=weights[offset:].tolist(), scale=m["scale"].tolist())
        out["experts"][name] = expert
    target = ROOT.parent.parent / "app/src/main/assets/url_v4.json.gz.bin"
    target.write_bytes(gzip.compress(json.dumps(out, ensure_ascii=False, separators=(",", ":")).encode(), mtime=0))
    # Use reserved addresses and offline regression samples. Never open listed URLs.
    urls = ["https://example.org/", "https://example.org/orders/42", "https://example.org/login?otp=123456",
            "https://xn--bcher-kva.example/path", "http://192.0.2.1/a", "https://user:pass@example.org/a#section"]
    import csv
    for file in ("phishvn_core_test", "phishtank_recent_positive_test"):
        with gzip.open(ROOT / "processed" / (file + ".csv.gz"), "rt", encoding="utf-8") as f:
            urls.extend(r["url"] for _, r in zip(range(50), csv.DictReader(f)))
    fixtures = []
    domains = DomainGroups(ROOT / "raw/public_suffix_list.dat")
    for value in urls:
        normalized, _, _, _ = normalized_url(value, domains)
        score, thresholds = shape_outputs(models, [{"url_text": normalized.split("://", 1)[1]}])
        fixtures.append(dict(url=value, normalized=normalized, score=float(score[0]),
                             review=float(thresholds["review"][0]), strong=float(thresholds["strong"][0])))
    target = ROOT.parent.parent / "app/src/androidTest/assets/url_v4_fixtures.json"
    target.write_text(json.dumps(fixtures, ensure_ascii=False), encoding="utf-8")
    print("Exported V4 and", len(fixtures), "fixtures")


if __name__ == "__main__":
    main()
