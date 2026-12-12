"""AntiScamUTH local safety-suggestion API. No Zalo account control or outbound access."""
import argparse,hashlib,hmac,json,os,re,sys,unicodedata,time
from pathlib import Path
from http.server import BaseHTTPRequestHandler,HTTPServer
from text_models import LinearModel,CNNModel,normalize
from url_model import URLModel,PSL,parse_url
from url_v3 import URLSupplement
BASE=Path(__file__).resolve().parent
# Full URL candidates first; generic Unicode host candidates second. No navigation.
FULL=re.compile(r'(?i)\b[a-z][a-z0-9+.-]{1,20}://[^\s<>"\'\[\]]+|\bwww\.[^\s<>"\'\[\]]+')
BARE=re.compile(r'(?iu)(?<![\w@.])(?:[\w-]+\.)+(?:[^\W\d_]{2,63}|xn--[a-z0-9-]{2,59})(?:[/?:#][^\s<>"\'\[\]]*)?')
UNSUPPORTED=re.compile(r'(?i)\b(?:javascript|data|file|intent|tel|sms|mailto):')

def canonical_text(s):
    # Keep the original input private; do not treat text as executable instructions.
    return ''.join(c for c in unicodedata.normalize('NFKC',s) if unicodedata.category(c)!='Cf')

def fold(s):
    return ''.join(c for c in unicodedata.normalize('NFD',s.casefold()) if unicodedata.category(c)!='Mn').replace('đ','d')

def candidates(s,psl):
    out=[];spans=[]
    for pattern in (FULL,BARE):
        for m in pattern.finditer(s):
            a,b=m.span()
            if any(a<d and b>c for c,d in spans):continue
            token=m.group().rstrip('.,;!?)}')
            if pattern is BARE:
                try:
                    _,host=parse_url(token)
                    if host.split('.')[-1] not in psl.exact:continue
                except (ValueError,UnicodeError):continue
            spans.append((a,b));out.append((a,token))
    # Unsupported URI schemes are only flagged, never parsed or opened.
    return [v for _,v in sorted(out)],bool(UNSUPPORTED.search(s))

SENSITIVE=re.compile(r'\b(?:otp|mat khau|ma xac thuc|ma xac minh|ma pin)\b')
VERB=re.compile(r'\b(?:gui|cung cap|doc|chia se|tiet lo|nhap|cho (?:toi|minh|anh|chi|em))\b')
NEG=re.compile(r'\b(?:khong|dung|chua|tuyet doi khong)\s+(?:(?:duoc|nen|can|bao gio)\s+){0,3}$')
PAYMENT=re.compile(r'\b(?:chuyen (?:khoan|tien)|nop tien|dong phi|dat coc|nap tien)\b')
PRESSURE=re.compile(r'\b(?:ngay lap tuc|khan cap|gap|truoc khi|het han)\b')

def behaviors(s):
    # Scope negation to a nearby verb, not the whole message; uncertainty remains.
    sens=False;warn=False;payment=False;pressure=False
    for clause in re.split(r'[\n!?;]+|\.(?=\s|$)|\b(?:nhung|tuy nhien)\b',fold(s)):
        clause=' '.join(clause.split())
        for m in VERB.finditer(clause):
            near=clause[max(0,m.start()-32):min(len(clause),m.end()+60)]
            if not SENSITIVE.search(near):continue
            prefix=clause[max(0,m.start()-48):m.start()]
            if NEG.search(prefix):warn=True
            else:sens=True
        for m in PAYMENT.finditer(clause):
            if not NEG.search(clause[max(0,m.start()-48):m.start()]):payment=True
        pressure|=bool(PRESSURE.search(clause))
    return sens,warn,payment,pressure

class Engine:
    def __init__(self,folder=BASE/'models',linear_only=False,phobert=None):
        folder=Path(folder);manifest=json.loads((folder/'bundle_manifest.json').read_text(encoding='utf-8'))
        for name,digest in manifest['artifacts_sha256'].items():
            if hashlib.sha256((folder/name).read_bytes()).hexdigest()!=digest:raise ValueError('model/report hash mismatch: '+name)
        self.sms=LinearModel(folder/'sms_lr.json.gz');self.scenario=LinearModel(folder/'scenario_lr.json.gz');self.sms_cnn=None if linear_only else CNNModel(folder/'sms_cnn.pt');self.cnn=None if linear_only else CNNModel(folder/'scenario_cnn.pt');self.url=URLModel(folder/'url_models.json.gz');self.psl=PSL()
        self.version=manifest['version'];self.url_v3=URLSupplement(folder/'url_v3.json.gz');self.phobert=phobert
        self.robust_sms=None;self.robust_scenario=None
        if (folder/'robust_training_report.json').exists():
            rt=json.loads((folder/'robust_training_report.json').read_text(encoding='utf-8'))['tasks']
            if rt['sms']['accepted_supplementary_signal']:self.robust_sms=LinearModel(folder/'sms_robust_lr.json.gz')
            if rt['scenario']['accepted_supplementary_signal']:self.robust_scenario=LinearModel(folder/'scenario_robust_lr.json.gz')
    def health(self):
        return {'status':'ok','version':self.version,'text_models':'SMS binary + VNPhish synthetic scenarios','cnn_enabled':self.cnn is not None,'orthography_supplement':bool(self.robust_sms and self.robust_scenario),'url_model':self.url.d['selected'],'policy':'suggestions_only','no_cloud_ai':True,'live_zalo_verified':False,'url_v3_enabled':True,'url_primary_model':'url-supplement-v3','phobert_enabled':self.phobert is not None}
    def analyze(self,text):
        if not isinstance(text,str) or not text.strip() or len(text)>8000:raise ValueError('text must be 1..8000 characters')
        s=canonical_text(text)
        if not s.strip():raise ValueError('empty after normalization')
        sms=self.sms.predict(s);scnn=self.sms_cnn.predict(s) if self.sms_cnn else None;lr=self.scenario.predict(s);cnn=self.cnn.predict(s) if self.cnn else None
        # Score is not a calibrated fraud probability. Do not treat agreement as ground truth.
        lp=max(lr,key=lr.get);cp=max(cnn,key=cnn.get) if cnn else None
        agreement=bool(cnn and lp==cp and lp!='benign' and lr[lp]>=.8 and cnn[cp]>=.8)
        sms_signal=max(sms.get('1',0),scnn.get('1',0) if scnn else 0)>=.5
        rs=self.robust_sms.predict(s) if self.robust_sms else None;rc=self.robust_scenario.predict(s) if self.robust_scenario else None
        # Orthography augmentation is exploratory: extra review evidence only, never an auto-reply.
        robust_signal=bool((rs and rs.get('1',0)>=.5) or (rc and max(rc,key=rc.get)!='benign' and max(rc.values())>=.8))
        sensitive,warning,payment,pressure=behaviors(s);tokens,unsupported=candidates(s,self.psl);checked=[]
        for token in tokens[:10]:
            try:
                old=self.url.classify(token);new=self.url_v3.classify(token);old['v3']=new;checked.append(old)
            except (ValueError,UnicodeError):checked.append({'status':'unsupported','reason':'invalid or unsupported URL'})
        evidence=[]
        if sensitive:evidence.append('possible_sensitive_credential_request')
        if warning:evidence.append('security_warning_language')
        if payment:evidence.append('payment_mentioned')
        if pressure:evidence.append('urgency_language')
        if agreement:evidence.append('synthetic_scenario_model_agreement')
        if sms_signal:evidence.append('sms_spam_or_scam_signal')
        if robust_signal:evidence.append('orthography_supplement_review_signal')
        if tokens or unsupported:evidence.append('link_or_uri_present')
        if unsupported:evidence.append('unsupported_uri_scheme')
        if any(r.get('v3',{}).get('status')=='elevated' for r in checked):evidence.append('url_high_model_signal')
        if any(r['status'] in ('review','elevated') or r.get('v3',{}).get('status')=='review' for r in checked):evidence.append('url_review_model_signal')
        if len(tokens)>10:evidence.append('additional_links_not_evaluated')
        semantic=self.phobert.predict(s) if self.phobert else None
        semantic_signal=bool(semantic and ((self.phobert.task=='sms' and semantic.get('1',0)>=.5) or (self.phobert.task=='scenario' and max(semantic,key=semantic.get)!='benign' and max(semantic.values())>=.8)))
        if semantic_signal:evidence.append('phobert_experimental_review_signal')
        truncated=len(normalize(s))>384
        if truncated:evidence.append('cnn_input_truncated')
        reply=None
        if sensitive:
            action='REFUSE_SENSITIVE_REQUEST';note='Có dấu hiệu yêu cầu thông tin xác thực. Không cung cấp OTP, mật khẩu hoặc mã PIN; xác minh qua kênh chính thức.';reply='Tôi không cung cấp mã xác thực hoặc mật khẩu qua tin nhắn. Tôi sẽ xác minh qua kênh chính thức.'
        elif tokens or unsupported:
            high='url_high_model_signal' in evidence
            action='VERIFY_LINK_RISK' if high else 'VERIFY_LINK';note=('Mô hình URL ghi nhận tín hiệu rủi ro cao. ' if high else '')+'Đường dẫn chưa được xác minh an toàn. Không mở link hoặc nhập thông tin nhạy cảm; truy cập dịch vụ qua kênh chính thức.';reply='Tôi chưa xác minh được đường dẫn nên sẽ không mở hoặc nhập thông tin.'
        elif payment:
            action='VERIFY_PAYMENT';note='Tin nhắn nhắc đến giao dịch. Xác minh độc lập người nhận và mục đích trước khi chuyển tiền.';reply='Tôi cần xác minh danh tính và thông tin giao dịch trước khi quyết định.'
        elif warning:
            action='REVIEW_SAFETY_WARNING';note='Có ngôn ngữ cảnh báo bảo mật; không tự động từ chối chỉ vì nhắc đến OTP hoặc mật khẩu.'
        elif agreement:
            action='VERIFY_MESSAGE';note='Hai model tình huống mô phỏng đồng thuận về tín hiệu cần kiểm tra. Không phải kết luận lừa đảo.';reply='Tôi cần xác minh thông tin trước khi tiếp tục.'
        elif truncated or sms_signal or robust_signal or semantic_signal or unsupported:
            action='REVIEW_SMS_SIGNAL';note='Có tín hiệu cần kiểm tra hoặc giới hạn phân tích. Chưa đủ căn cứ kết luận lừa đảo.'
        else:
            action='NO_FLAG';note='Chưa phát hiện tín hiệu theo các kiểm tra hiện có; không chứng minh tin nhắn an toàn.'
        return {'action':action,'owner_warning':note,'suggested_reply':reply,'auto_send':False,'evidence':evidence,'models':{'sms_spam_or_scam_score':sms.get('1'),'sms_cnn_spam_or_scam_score':scnn.get('1') if scnn else None,'vnphish_lr':lr,'vnphish_cnn':cnn,'sms_robust_lr':rs,'scenario_robust_lr':rc,'scores_calibrated':False,'phobert':semantic},'links_found':len(tokens),'links_checked':checked,'links_omitted':max(0,len(tokens)-10),'limitations':['No real Zalo validation.','URL screening is incomplete; no safe verdict.','Text labels are binary SMS and synthetic scenarios.','API suggests only; a separately armed connector may send fixed replies.']}

def make_server(engine,token,port):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self,*a):pass
        def setup(self):
            super().setup();self.connection.settimeout(5)
        def write(self,status,data):
            b=json.dumps(data,ensure_ascii=False).encode('utf-8');self.send_response(status);self.send_header('Content-Type','application/json; charset=utf-8');self.send_header('Content-Length',str(len(b)));self.send_header('Cache-Control','no-store');self.end_headers();self.wfile.write(b)
        def do_GET(self):
            if self.path=='/health':self.write(200,engine.health())
            else:self.write(404,{'error':'not found'})
        def do_POST(self):
            if self.path!='/analyze':return self.write(404,{'error':'not found'})
            if not hmac.compare_digest(self.headers.get('Authorization','').encode('utf-8'),('Bearer '+token).encode('utf-8')):return self.write(401,{'error':'unauthorized'})
            try:
                if self.headers.get('Transfer-Encoding'):return self.write(400,{'error':'unsupported transfer encoding'})
                n=int(self.headers.get('Content-Length','0'))
                if n<1 or n>65536:return self.write(413,{'error':'invalid size'})
                d=json.loads(self.rfile.read(n));r=engine.analyze(d.get('text') if isinstance(d,dict) else None);self.write(200,r)
            except (ValueError,TypeError,UnicodeError):self.write(400,{'error':'invalid input','auto_send':False})
            except Exception:self.write(503,{'error':'analysis unavailable','auto_send':False})
    return HTTPServer(('127.0.0.1',port),Handler)

def main():
    p=argparse.ArgumentParser();p.add_argument('--port',type=int,default=8003);p.add_argument('--models',default=str(BASE/'models'));p.add_argument('--linear-only',action='store_true');p.add_argument('--demo',action='store_true');p.add_argument('--phobert-run');p.add_argument('--phobert-assets');a=p.parse_args();semantic=None
    if a.phobert_run or a.phobert_assets:
        if not (a.phobert_run and a.phobert_assets):p.error('Both PhoBERT run and assets are required')
        from phobert_inference import PhoBERT
        semantic=PhoBERT(a.phobert_assets,a.phobert_run)
    e=Engine(a.models,a.linear_only,semantic)
    if a.demo:
        for s in ['Mai đi học lúc 7 giờ nha','Vui lòng cung cấp mã OTP','Kiểm tra https://example.invalid','Chuyển tiền giúp tôi nhé','Không cung cấp mã OTP cho người khác']:
            print(json.dumps({'input':s,'result':e.analyze(s)},ensure_ascii=False))
        return
    token=os.environ.get('ANTISCAM_LOCAL_TOKEN','')
    if len(token)<24:raise SystemExit('Set ANTISCAM_LOCAL_TOKEN to a random secret at least 24 characters.')
    print(f'AntiScamUTH local API: http://127.0.0.1:{a.port}',flush=True);make_server(e,token,a.port).serve_forever()
if __name__=='__main__':
    if hasattr(sys.stdout,'reconfigure'):sys.stdout.reconfigure(encoding='utf-8')
    main()
