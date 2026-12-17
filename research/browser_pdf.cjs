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
