"""Explicit candidate packaging. SMS production artifacts are never changed."""
import hashlib
import gzip
import json
from pathlib import Path

ROOT=Path(__file__).resolve().parents[2]


def main():
    folder=ROOT/'model/url_candidate_v1'
    raw=(folder/'url_model.json').read_bytes()
    manifest=json.loads((folder/'model_manifest.json').read_text(encoding='utf8'))
    assert hashlib.sha256(raw).hexdigest()==manifest['artifact_sha256']
    report=json.loads((folder/'metrics.json').read_text(encoding='utf8'))
    assert report['export_max_probability_error']<1e-10
    (ROOT/'app/src/main/assets/url_candidate_v1.json').write_bytes(raw)
    artifact=json.loads(raw)
    (ROOT/'ios/url-model-candidate.js').write_text('globalThis.URL_MODEL_CANDIDATE = '+json.dumps(artifact,ensure_ascii=True,separators=(',',':'))+';\n',encoding='utf8')
    sms=gzip.decompress((ROOT/'model/group_cv_v1/android_weights.json.gz').read_bytes())
    sms_target=ROOT/'ios/sms-weights.json'
    if sms_target.exists():
        assert json.loads(sms_target.read_text(encoding='utf8'))==json.loads(sms), 'Existing SMS asset differs; refusing overwrite'
    else:
        sms_target.write_bytes(sms)
    print('Packaged candidate only; Android/iOS native validation still required.')


if __name__=='__main__':main()
