"""Explicit network setup, then hash-locked offline asset loading."""
import argparse,os,json,re
from pathlib import Path
import hashlib
def sha(path):
    h=hashlib.sha256()
    with Path(path).open("rb") as f:
        for b in iter(lambda:f.read(1024*1024),b""):h.update(b)
    return h.hexdigest()
BASE='vinai/phobert-base'

def files(path):return {p.relative_to(path).as_posix():sha(p) for p in sorted(path.rglob('*')) if p.is_file() and '.cache' not in p.relative_to(path).parts and not p.name.endswith('.lock')}
def check(folder):
    folder=folder.resolve();m=json.loads((folder/'asset_manifest.json').read_text(encoding='utf8'))
    if m['model_id']!=BASE or not re.fullmatch(r'[0-9a-f]{40}',m['revision']):raise ValueError('Unexpected upstream model or revision')
    for name in ('base','segmenter'):
        if not m['files'][name] or files(folder/name)!=m['files'][name]:raise ValueError('Asset checksum mismatch: '+name)
    return m

def download(folder):
    from huggingface_hub import HfApi,snapshot_download
    import py_vncorenlp
    folder=folder.resolve();folder.mkdir(parents=True,exist_ok=True)
    if (folder/'asset_manifest.json').exists():return check(folder)
    print("Resolving PhoBERT revision",flush=True);info=HfApi().model_info(BASE)
    rev=info.sha
    if not rev or not re.fullmatch(r'[0-9a-f]{40}',rev):raise ValueError('Cannot resolve model revision')
    names={x.rfilename for x in (info.siblings or [])}
    weight='model.safetensors' if 'model.safetensors' in names else 'pytorch_model.bin' if 'pytorch_model.bin' in names else None
    if weight is None:raise ValueError('No supported single-file checkpoint in model repository')
    base=folder/'base'
    other=base/('pytorch_model.bin' if weight=='model.safetensors' else 'model.safetensors')
    if other.exists():raise ValueError('Mixed unfinished checkpoint folder; use a clean asset directory, do not delete existing assets automatically')
    print("Downloading verified upstream assets",flush=True);snapshot_download(BASE,revision=rev,local_dir=base,allow_patterns=['config.json','tokenizer.json','tokenizer_config.json','special_tokens_map.json','vocab.txt','bpe.codes',weight,'README.md','LICENSE*'])
    for required in ('config.json','vocab.txt','bpe.codes',weight):
        if not (base/required).is_file():raise ValueError('Incomplete PhoBERT assets: '+required)
    seg=folder/'segmenter';seg.mkdir(exist_ok=True);cwd=os.getcwd()
    print("Downloading RDRSegmenter resources",flush=True)
    try:py_vncorenlp.download_model(save_dir=str(seg))
    finally:os.chdir(cwd)
    if not (seg/'VnCoreNLP-1.2.jar').is_file() or not (seg/'models').is_dir():raise ValueError('Incomplete VnCoreNLP assets')
    m={'model_id':BASE,'revision':rev,'files':{n:files(folder/n) for n in ('base','segmenter')},'note':'Local snapshot checksums; record upstream revision, not independent signature.'}
    (folder/'asset_manifest.json').write_text(json.dumps(m,indent=2)+'\n',encoding='utf8');return check(folder)

class Segmenter:
    def __init__(self,folder):
        import py_vncorenlp,threading
        cwd=os.getcwd();self.lock=threading.Lock()
        try:self.rdr=py_vncorenlp.VnCoreNLP(annotators=['wseg'],save_dir=str((folder/'segmenter').resolve()))
        finally:os.chdir(cwd)
    def __call__(self,text):
        import unicodedata
        text=' '.join(unicodedata.normalize('NFC',text).split())
        if not text:raise ValueError('Empty input')
        with self.lock:out=' '.join(self.rdr.word_segment(text))
        if not out.strip():raise ValueError('Segmentation returned empty text')
        return out
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('--folder',type=Path,required=True);p.add_argument('--check-only',action='store_true');a=p.parse_args();m=check(a.folder) if a.check_only else download(a.folder);print('ASSET HASHES VERIFIED:',m['revision'])
