"""Only load a completed local fine-tuning run; no download or remote code."""
import json
from pathlib import Path
from phobert_assets import check,files,sha,Segmenter
from text_models import normalize
class PhoBERT:
    def __init__(self,assets,run):
        import torch
        from transformers import AutoTokenizer,AutoModelForSequenceClassification
        assets=Path(assets).resolve();run=Path(run).resolve();m=json.loads((run/'training_report.json').read_text(encoding='utf8'))
        if m['status']!='TRAINED_RESEARCH' or m['task'] not in ('sms','scenario'):raise ValueError('Not a completed PhoBERT run')
        check(assets)
        if sha(assets/'asset_manifest.json')!=m['assets_manifest_sha256']:raise ValueError('Asset hash mismatch')
        path=(run/m['checkpoint']).resolve()
        if path.parent!=run or files(path)!=m['checkpoint_sha256']:raise ValueError('Checkpoint hash mismatch')
        self.t=torch;self.seg=Segmenter(assets);self.task=m['task'];self.labels=m['labels'];self.tok=AutoTokenizer.from_pretrained(path,local_files_only=True,trust_remote_code=False,use_fast=False);self.net=AutoModelForSequenceClassification.from_pretrained(path,local_files_only=True,trust_remote_code=False,use_safetensors=True).eval();self.net.to('cpu')
    def predict(self,text):
        b=self.tok(self.seg(normalize(text)),max_length=128,truncation=True,return_tensors='pt')
        with self.t.inference_mode():p=self.net(**b).logits.softmax(1)[0].tolist()
        if not all(0<=v<=1 for v in p):raise ValueError('Invalid PhoBERT output')
        return dict(zip(self.labels,p))
