// Headless Chrome, private pipe and disposable E: profile. Test server supplies no real secrets.
const {spawn}=require('node:child_process');
const fs=require('node:fs'), path=require('node:path'), crypto=require('node:crypto');
const assert=require('node:assert/strict');
const {setTimeout:delay}=require('node:timers/promises');
const port=Number(process.env.UTH_TEST_PORT);
assert(Number.isInteger(port)&&port>=1024&&port<=65535,'Run with python -m research.browser_pdf');
const output=fs.mkdtempSync(path.join(__dirname,'audio-cache','pdf-proof-'));
const browser=spawn(path.join(process.env.ProgramFiles,'Google','Chrome','Application','chrome.exe'),[
 '--headless','--remote-debugging-pipe','--disable-background-networking','--disable-sync',
 '--no-first-run','--no-default-browser-check','--disable-component-update','--disable-extensions',
 '--user-data-dir='+path.join(output,'profile'),'about:blank'
],{windowsHide:true,stdio:['ignore','ignore','ignore','pipe','pipe']});
const pending=new Map();
let sequence=0,buffer='';
browser.stdio[4].setEncoding('utf8');
browser.stdio[4].on('data',chunk=>{
 buffer+=chunk;
 let end;
 while((end=buffer.indexOf('\0'))>=0){
  const obj=JSON.parse(buffer.slice(0,end));
  buffer=buffer.slice(end+1);
  const entry=pending.get(obj.id);
  if(!entry)continue;
  pending.delete(obj.id);
  clearTimeout(entry.timer);
  if(obj.error)entry.reject(Error(obj.error.message));else entry.resolve(obj.result);
 }
});
function call(method,params={},sessionId){
 return new Promise((resolve,reject)=>{
  const id=++sequence;
  const timer=setTimeout(()=>reject(Error('Timeout: '+method)),15000);
  pending.set(id,{resolve,reject,timer});
  browser.stdio[3].write(JSON.stringify({id,method,params,sessionId})+'\0');
 });
}
async function main(){
 const {targetId}=await call('Target.createTarget',{url:'about:blank'});
 const {sessionId}=await call('Target.attachToTarget',{targetId,flatten:true});
 async function evaluate(expression){
  const answer=await call('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true},sessionId);
  if(answer.exceptionDetails)throw Error('Page evaluation failed: '+answer.exceptionDetails.text);
  return answer.result.value;
 }
 await call('Browser.setDownloadBehavior',{behavior:'allow',downloadPath:output});
 const capture=process.argv.includes('--capture');
 const core=process.argv.includes('--core');
 if(capture)await call('Emulation.setDeviceMetricsOverride',{width:1440,height:1050,deviceScaleFactor:1,mobile:false},sessionId);
 await call('Page.navigate',{url:'http://127.0.0.1:'+port+'/'},sessionId);
 for(let i=0;i<100&&!await evaluate("!!document.querySelector('#password')");i++)await delay(100);
 const hash=await evaluate('('+exercise.toString()+')('+capture+','+core+')');
 assert.match(hash,/^[a-f0-9]{64}$/);
 const file=path.join(output,'UTH-report-'+hash.slice(0,12)+'.pdf');
 for(let i=0;i<100&&!fs.existsSync(file);i++)await delay(100);
 const pdf=fs.readFileSync(file);
 assert.equal(pdf.subarray(0,5).toString(),'%PDF-');
 assert.equal(crypto.createHash('sha256').update(pdf).digest('hex'),hash);
 assert(!pdf.toString('utf8').includes('TEST-ONLY-REDACT'));
 if(core)for(const fragment of ['Anh đổi số','Chuyển tiền cho anh'])assert(!pdf.includes(Buffer.from(fragment)));
 if(capture)for(const fragment of ['hư mic','5 triệu','bạn anh'])assert(!pdf.includes(Buffer.from(fragment)));
 console.log('PASS real Chrome PDF download, redaction and SHA-256',pdf.length,hash);
 if(process.argv.includes('--v11')){
  await evaluate('('+v11.toString()+')()');
  for(const width of [320,375,768,1280]){
   await call('Emulation.setDeviceMetricsOverride',{width,height:980,deviceScaleFactor:1,mobile:false},sessionId);
   assert(await evaluate('document.documentElement.scrollWidth<=innerWidth+1'),'overflow '+width);
  }
  console.log('PASS V11 isolated drill, session reset, filters, owner provision/duplicate, vault hash and history, mobile widths');
 }
 if(capture){
  const ready=await evaluate("document.getElementById('result').dataset.level==='HIGH_RISK' && !document.getElementById('password').value && !document.getElementById('body').value");
  assert(ready,'Expected real high risk and empty inputs');
  const {data}=await call('Page.captureScreenshot',{format:'png'},sessionId);
  fs.writeFileSync(path.join(__dirname,'soc-demo-v7.png'),Buffer.from(data,'base64'),{flag:'wx'});
  console.log('PASS Mini SOC four-turn demonstration');
 }
 await evaluate("document.getElementById('login').click()");
 for(let i=0;i<100&&await evaluate("document.getElementById('login').disabled");i++)await delay(50);
 assert(await evaluate("document.getElementById('submit').disabled"),'logout');
 if(core){
  assert(await evaluate("!document.getElementById('graph').textContent && document.getElementById('fetchGraph').disabled"),'graph on logout');
  console.log('PASS real Core: hidden media, multi-turn high risk, graph, logout cleanup');
 }
}
async function v11(){
 const el=id=>document.getElementById(id);
 async function wait(fn,msg){
   for(let i=0;i<120;i++){if(fn())return;await new Promise(r=>setTimeout(r,40))}
   throw Error(msg);
 }
 const check=(x,msg)=>{if(!x)throw Error(msg)};
 const action=name=>[...el('list').querySelectorAll('button')].find(b=>b.textContent===name);
 check(el('provision').hidden&&!action('Lịch sử xử lý')&&!action('Kiểm tra bằng chứng'),'judge RBAC');
 const panel=document.querySelector('.drill');panel.open=true;panel.querySelector('input').click();
 action('Lịch sử diễn tập').click();await wait(()=>el('history').textContent.includes('Tạo'),'judge history');
 action('Diễn tập: Điều tra').click();await wait(()=>el('list').textContent.includes('INVESTIGATING'),'judge status');
 el('caseFilter').value='INVESTIGATING';el('caseFilter').dispatchEvent(new Event('change'));
 check(el('summary').querySelector('b').textContent==='1'&&el('list').querySelectorAll('article').length===1,'filtered count');
 check(document.querySelector('.drill input').checked,'drill checklist');
 el('riskFilter').value='INSUFFICIENT_DATA';el('riskFilter').dispatchEvent(new Event('change'));
 check(el('export').disabled&&el('summary').querySelector('b').textContent==='0','empty export');
 el('resetFilters').click();el('login').click();await wait(()=>!el('login').disabled,'logout');
 check(!el('history').textContent&&!el('expected').value&&!el('list').children.length,'logout cleanup');
 el('account').value='owner';el('password').value='fixture-owner-ephemeral';el('login').click();
 await wait(()=>!el('provision').hidden&&el('visibleCount').textContent.includes('0 / 0'),'owner isolation');
 el('provision').open=true;
 for(const [name,phrase] of [['judge','Bí danh cần'],['fixture_user','Đã tạo'],['fixture_user','đã được sử dụng']]){
   el('alias').value=name;el('newPass').value='generated-test-user-only';el('createButton').click();
   await wait(()=>el('created').textContent.includes(phrase),'account: '+phrase);check(!el('newPass').value,'secret cleanup');
 }
 el('body').value='TEST-ONLY-REDACT';el('save').checked=true;el('submit').click();
 await wait(()=>action('Kiểm tra bằng chứng'),'saved fixture');
 action('Kiểm tra bằng chứng').click();await wait(()=>el('reportStatus').textContent.includes('khớp SHA-256'),'vault hash');
 action('Lịch sử xử lý').click();await wait(()=>el('history').textContent.includes('Đọc bằng chứng'),'read audit');
 check(!el('list').textContent.includes('TEST-ONLY-REDACT')&&!action('Lịch sử diễn tập'),'no raw text or demo buttons');
}
async function exercise(capture,core){
 const el=id=>document.getElementById(id);
 async function wait(fn){
  for(let i=0;i<120;i++){if(fn())return;await new Promise(r=>setTimeout(r,50))}
  throw Error('UI timeout');
 }
 el('account').value='judge';
 el('password').value='fixture-judge-ephemeral';
 el('login').click();
 await wait(()=>!el('submit').disabled);
 const turns=core?['Anh đổi số','Chuyển tiền cho anh','Chuyển tiền cho anh']:
  capture?['Anh mới đổi số điện thoại.','Anh đang hư mic.','Anh cần chuyển gấp 5 triệu.','Chuyển vào tài khoản bạn anh nhé.']:['TEST-ONLY-REDACT'];
 for(const text of turns){
  el('body').value=text;
  el('submit').click();
  await wait(()=>!el('submit').disabled&&!el('body').value);
 }
 await wait(()=>!el('export').disabled&&!!el('list').querySelector('article'));
 if(core){
  if(!document.querySelector('main[data-profile="core"]')||
    ['media','video'].some(mode=>document.querySelector('[data-mode="'+mode+'"]').getClientRects().length)||
    el('result').dataset.level!=='HIGH_RISK')throw Error('Core profile or SMS');
  el('fetchGraph').closest('details').open=true;
  el('fetchGraph').click();
  await wait(()=>!!el('graph').querySelector('ol li b'));
  if(!el('graph').textContent.includes('2 sự cố')||el('graph').textContent.includes('Chuyển tiền cho anh'))throw Error('Graph support or privacy');
 }
 el('export').click();
 await wait(()=>el('expected').value.length===64);
 const hash=el('expected').value;
 return hash;
}
main().catch(error=>{console.error(error.message);process.exitCode=1}).finally(async()=>{
 await call('Browser.close').catch(()=>browser.kill());
});
