"""AntiScamUTH V3: official pinned file downloads, without Hub metadata API.
Copy beside phobert_assets.py. No packages, model or training scripts modified.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path

import requests

from phobert_assets import BASE, check, files, sha

REV = '01daacda68afe13d83023d16ec647239e344a1e6'
WEIGHT = 'pytorch_model.bin'
WEIGHT_SHA256 = 'a0b0f0912c710147fbaac015b0a4011216a0061a56c03b840b639e40d3bb49cc'
NAMES = ('config.json', 'vocab.txt', 'bpe.codes', 'tokenizer.json', 'README.md', WEIGHT)


def fetch(session, base, name):
    dest = base / name
    if name == WEIGHT and dest.is_file() and sha(dest) == WEIGHT_SHA256:
        print('Reusing verified checkpoint', flush=True)
        return
    if name == WEIGHT and dest.exists():
        raise RuntimeError('Existing checkpoint has different SHA256; preserve it and move it out of the base folder before retrying.')
    tmp = dest.with_name(dest.name + '.resolver.part')
    url = f'https://huggingface.co/{BASE}/resolve/{REV}/{name}'
    print('Downloading ' + name, flush=True)
    try:
        with session.get(url, stream=True, timeout=(20, 90)) as response:
            if response.status_code == 429:
                raise RuntimeError('HTTP 429: official file resolver is also rate limited. Stop and follow Hugging Face reset/support guidance. RateLimit: ' + response.headers.get('RateLimit', 'not supplied'))
            if response.status_code != 200:
                raise RuntimeError(f'HTTP {response.status_code} downloading {name}; no file accepted.')
            if 'text/html' in response.headers.get('Content-Type', '').lower():
                raise RuntimeError('Unexpected HTML response for ' + name)
            total = int(response.headers.get('Content-Length') or 0)
            n = last = 0
            h = hashlib.sha256()
            with tmp.open('wb') as f:
                for chunk in response.iter_content(1024 * 1024):
                    if not chunk:
                        continue
                    f.write(chunk)
                    h.update(chunk)
                    n += len(chunk)
                    if n - last >= 32 * 1024 * 1024:
                        print(f'  {n / 1024**2:.0f} MiB' + (f' / {total / 1024**2:.0f} MiB' if total else ''), flush=True)
                        last = n
            if not n or (total and n != total and not response.headers.get('Content-Encoding')):
                raise RuntimeError('Incomplete download: ' + name)
            if name == WEIGHT and h.hexdigest() != WEIGHT_SHA256:
                raise RuntimeError('Upstream SHA256 mismatch; checkpoint rejected.')
            if dest.exists():
                if sha(dest) != h.hexdigest():
                    raise RuntimeError('Existing file differs from pinned upstream file: ' + name + '; preserved original.')
                tmp.unlink()
            else:
                tmp.replace(dest)
            print('OK ' + name, flush=True)
    except requests.RequestException as exc:
        raise RuntimeError(f'Network error downloading {name}: {type(exc).__name__}') from None
    finally:
        if tmp.exists():
            tmp.unlink()


def download(folder):
    import py_vncorenlp
    folder = folder.resolve()
    folder.mkdir(parents=True, exist_ok=True)
    manifest = folder / 'asset_manifest.json'
    if manifest.exists():
        print('Checking existing asset manifest (not overwriting)', flush=True)
        return check(folder)
    base = folder / 'base'
    base.mkdir(exist_ok=True)
    if (base / 'model.safetensors').exists():
        raise RuntimeError('Existing alternative checkpoint; do not mix checkpoint formats.')
    with requests.Session() as session:
        for name in NAMES:
            fetch(session, base, name)
    config = json.loads((base / 'config.json').read_text(encoding='utf-8'))
    if config.get('model_type') != 'roberta' or config.get('hidden_size') != 768:
        raise RuntimeError('Unexpected PhoBERT-base configuration')
    if sha(base / WEIGHT) != WEIGHT_SHA256:
        raise RuntimeError('Checkpoint verification failed')
    seg = folder / 'segmenter'
    seg.mkdir(exist_ok=True)
    cwd = os.getcwd()
    print('Downloading official RDRSegmenter resources', flush=True)
    try:
        py_vncorenlp.download_model(save_dir=str(seg))
    finally:
        os.chdir(cwd)
    for name in ('VnCoreNLP-1.2.jar', 'models/wordsegmenter/vi-vocab', 'models/wordsegmenter/wordsegmenter.rdr'):
        p = seg / name
        if not p.is_file() or not p.stat().st_size:
            raise RuntimeError('Incomplete VnCoreNLP assets: ' + name)
    m = {'model_id': BASE, 'revision': REV,
         'files': {n: files(folder / n) for n in ('base', 'segmenter')},
         'note': 'Official pinned resolver; upstream SHA256 checked for pytorch_model.bin; other local checksums recorded, not independent signatures.',
         'upstream_weight_sha256': WEIGHT_SHA256}
    temp_manifest = folder / 'asset_manifest.json.part'
    temp_manifest.write_text(json.dumps(m, indent=2) + '\n', encoding='utf-8')
    temp_manifest.replace(manifest)
    return check(folder)


if __name__ == '__main__':
    p = argparse.ArgumentParser()
    p.add_argument('--folder', required=True, type=Path)
    args = p.parse_args()
    try:
        m = download(args.folder)
        print('ASSET HASHES VERIFIED:', m['revision'], flush=True)
    except Exception as e:
        print('ASSETS FAILED:', str(e), flush=True)
        raise SystemExit(1)
