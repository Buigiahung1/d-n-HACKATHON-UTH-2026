// Local fixture only: no actual credentials, file contents, models or network calls.
// node research/test-soc-ui.cjs --serve ; open http://127.0.0.1:18193/
const fs=require('node:fs'),assert=require('node:assert/strict'),vm=require('node:vm'),http=require('node:http');
const html=fs.readFileSync(__dirname+'/../api/soc.html','utf8');
const src=html.split('<script>')[1].split('</script>')[0];
new vm.Script(src);
const ctx={};
vm.runInNewContext(src.slice(src.indexOf('function filePlan('),src.indexOf('// End upload policy')),ctx);
for(const [mode,ext,size] of [['file','.apk',12*2**20],['video','.mp4',24*2**20],['media','.png',4400000],['media','.wav',4400000]]){
 const result=ctx.filePlan(mode,{name:'fixture.PRIVATE'+ext.toUpperCase(),size});
 assert.equal(result.path,mode==='media'?(ext==='.wav'?'audio':'image'):mode);
 assert.equal(result.extension,ext);
 assert.throws(()=>ctx.filePlan(mode,{name:'x'+ext,size:size+1}));
 assert.throws(()=>ctx.filePlan(mode,{name:'x'+ext,size:0}));
}
assert.throws(()=>ctx.filePlan('video',{name:'private.apk',size:100}));
assert.throws(()=>ctx.filePlan('media',{name:'private.avi',size:100}));
assert.throws(()=>ctx.filePlan('video',undefined));
assert.equal((html.match(/id="submit"/g)||[]).length,1);
console.log('PASS: upload modes, size boundaries, invalid types, empty selection');
vm.runInNewContext(src.slice(src.indexOf('function displayFields('),src.indexOf('async function localHash('))+
 src.slice(src.indexOf(' const reasons={'),src.indexOf('function explainResult(')),ctx);
const incident={created:1700000000,source:'sms',status:'OPEN',risk:'HIGH_RISK',codes:'TRANSFER,private@example.test,PRIVATE,constructor'};
assert(!ctx.displayFields(incident).join('|').includes('PRIVATE'));
assert(ctx.displayFields(incident).join('|').includes('Chuyển')||ctx.displayFields(incident).join('|').includes('chuyển'));
assert(!ctx.displayFields({...incident,source:'PRIVATE',risk:'PRIVATE',status:'PRIVATE'}).join('|').includes('PRIVATE'));
assert.equal(ctx.matchesFilter(incident,'chuyển', 'OPEN','HIGH_RISK'),true);
assert.equal(ctx.matchesFilter(incident,'transfer','OPEN','REVIEW'),false);
assert.equal(ctx.matchesFilter(incident,'','DISMISSED','HIGH_RISK'),false);
assert.equal(ctx.matchesFilter(incident,'private','',''),false);
assert.equal(ctx.matchesFilter(incident,'transfer','',''),true);
console.log('PASS: V11 redacted event fields, risk/status AND search and signal labels');

async function exercise(){
 const frame=document.querySelector('iframe'),w=frame.contentWindow,d=w.document;
 const el=id=>d.getElementById(id),lines=document.querySelector('pre');
 let rows=[],role='',last,submitCount=0,clearCount=0,downloads=0,prints=0,fail=false,created=0;
 const check=(v,msg)=>{if(!v)throw Error(msg);lines.textContent+='PASS '+msg+'\n'};
 const wait=async fn=>{for(let i=0;i<120;i++){if(fn())return;await new Promise(r=>setTimeout(r,25))}throw Error('Timeout '+String(fn))};
 const click=id=>el(id).click();
 const setFile=(id,name,data='unit')=>{
   const dt=new w.DataTransfer();dt.items.add(new w.File([data],name));el(id).files=dt.files;el(id).dispatchEvent(new w.Event('change'));
 };
 let pdf;
 w.print=()=>prints++;
 w.URL.createObjectURL=blob=>{pdf=blob;return 'blob:fixture'};
 w.HTMLAnchorElement.prototype.click=function(){downloads++};
 w.fetch=async(url,init)=>{
   const path=url.split('/').pop(),data=JSON.parse(init.body);
   const answer=(obj,status=200)=>new w.Response(obj===null?null:JSON.stringify(obj),{status});
   if(path==='login'){if(data.password!=='fixture-only')return answer({},403);role=data.account;return answer({account:role,session:'fixture'})}
   if(path==='logout'){role='';return answer(null,204)}
   if(path==='create'){
     if(role!=='owner'||Object.keys(data).sort().join(',')!=='password,username')throw Error('Wrong account scope');
     return answer(null,++created===1?201:409);
   }
   if(['history','resolve'].includes(path)&&url.includes('/demo/')!==(role==='judge'))return answer({},403);
   if(path==='metrics')return answer({sms:{n:1,errors:0,p50Ms:5,p95Ms:5}});
   if(path==='graph')return answer({incidents:3,totalLinks:1,links:[{left:'SECRECY',right:'TRANSFER',support:2}]});
   if(path==='events')return answer(rows);
   if(path==='clear'){clearCount++;return answer(null,204)}
   if(path==='history')return answer([{operation:'create',time:1700000000}]);
   if(path==='evidence')return answer({base64:'YWJj',sha256:'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad'});
   if(path==='resolve'){rows.find(r=>r.id===data.id).status=data.status;return answer(null,204)}
   if(fail)return answer({},429);
   last={path,data};submitCount++;
   rows.unshift({id:String(submitCount),created:1700000000,source:path,risk:'REVIEW',codes:'TRANSFER',status:'OPEN',saved:!!data.retain});
   return answer({risk:'REVIEW',evidence:['TRANSFER'],action:'Kiểm tra lại.',
     file:path==='file'?{sha256:'0'.repeat(64),sizeBytes:4,kind:'APK',engines:{ClamAV:'unavailable',YARA:'no_match'},permissions:['CAMERA']}:null,
     video:path==='video'?{framesAnalyzed:0,framesSampled:2,model:null,assessment:'INSUFFICIENT_DATA'}:null});
 };
 const button=label=>[...el('list').querySelectorAll('button')].find(x=>x.textContent===label);
 const login=async account=>{el('account').value=account;el('password').value='fixture-only';click('login');await wait(()=>!el('submit').disabled)};
 const analyze=async()=>{click('submit');await wait(()=>!el('submit').disabled)};
 try{
   check(el('submit').disabled,'logged-out analysis disabled');
   el('password').value='wrong';click('login');await wait(()=>!el('login').disabled);
   check(el('submit').disabled&&el('password').value==='','failed login reset');
   await login('judge');
   await analyze();check(!submitCount,'empty SMS blocked');
   el('body').value='fixture';await analyze();await wait(()=>el('list').querySelector('article'));
   check(last.path==='sms'&&!last.data.retain&&!button('Điều tra'),'Judge SMS and RBAC');
   check(el('provision').hidden&&!button('Kiểm tra bằng chứng'),'Judge has no provision or evidence');
   button('Lịch sử diễn tập').click();await wait(()=>el('history').textContent.includes('Diễn tập'));
   button('Diễn tập: Điều tra').click();await wait(()=>el('list').textContent.includes('INVESTIGATING'));
   check(true,'isolated Judge drill and history');
   el('riskFilter').value='HIGH_RISK';el('riskFilter').dispatchEvent(new w.Event('change'));
   check(!el('list').querySelector('article')&&el('summary').querySelector('b').textContent==='0'&&el('export').disabled,'filtered empty dashboard');
   click('resetFilters');
   el('patterns').open=true;click('fetchGraph');await wait(()=>!!el('graph').querySelector('li'));
   check(el('graph').textContent.includes('giữ bí mật')&&el('graph').textContent.includes('2 sự cố'),'aggregate graph');
   click('clear');await wait(()=>clearCount===1&&!el('submit').disabled);
   for(const [mode,ext,path] of [['media','.png','image'],['media','.wav','audio'],['file','.apk','file'],['video','.mp4','video']]){
     d.querySelector('[data-mode="'+mode+'"]').click();
     const before=submitCount;setFile('file','PRIVATE'+ext);
     check(submitCount===before,'selection alone never posts '+ext);
     await analyze();
     check(last.path===path&&!JSON.stringify(last.data).includes('PRIVATE')&&!last.data.retain,'explicit '+path+' private upload');
     if(mode!=='media')check(last.data.filename===ext&&Object.keys(last.data).length===2,'extension only '+ext);
     if(mode==='file')check(['ClamAV: không khả dụng','YARA: không khớp','CAMERA'].every(s=>el('result').textContent.includes(s)),'scanner status distinguishes unavailable from no match');
   }
   check(el('result').textContent.includes('0')&&el('result').textContent.includes('2'),'frame counts');
   el('filter').value='no-match';el('filter').dispatchEvent(new w.Event('input'));
   await wait(()=>!el('list').querySelector('article'));check(true,'filter empty');
   el('filter').value='';el('filter').dispatchEvent(new w.Event('input'));await wait(()=>el('list').querySelector('article'));
   click('print');check(prints===1,'print');
   click('export');await wait(()=>downloads===1);check(pdf.type==='application/pdf','PDF download');
   setFile('pdfFile','fixture.pdf',pdf);click('verify');await wait(()=>el('reportStatus').textContent.startsWith('PDF khớp'));
   setFile('pdfFile','fixture.pdf','changed');click('verify');await wait(()=>el('reportStatus').textContent.includes('không khớp'));check(true,'hash + tamper');
   click('login');await wait(()=>!el('login').disabled);check(!el('list').children.length&&!el('reportStatus').textContent,'logout clears');
   check(!el('graph').textContent&&!el('patterns').open&&el('fetchGraph').disabled,'graph clears');
   rows=[];await login('owner');el('body').value='demo';el('save').checked=true;await analyze();await wait(()=>button('Lịch sử xử lý'));
   check(!el('provision').hidden&&!button('Lịch sử diễn tập'),'Owner permissions');
   el('provision').open=true;el('alias').value='judge';el('newPass').value='fixture-passphrase';click('createButton');
   check(!created&&!el('newPass').value,'reserved alias blocked');
   for(const phrase of ['Đã tạo','đã được sử dụng']){
     el('alias').value='fixture_user';el('newPass').value='fixture-passphrase';click('createButton');
     await wait(()=>el('created').textContent.includes(phrase));check(!el('newPass').value,'account '+phrase);
   }
   button('Lịch sử xử lý').click();await wait(()=>el('history').textContent.includes('Tạo'));check(true,'audit history');
   button('Kiểm tra bằng chứng').click();await wait(()=>el('reportStatus').textContent.includes('khớp SHA-256'));check(true,'evidence hash');
   for(const width of [320,375,768,1280]){
     frame.style.width=width+'px';await new Promise(r=>setTimeout(r,80));
     check(d.documentElement.scrollWidth<=width+1,'no horizontal overflow '+width);
   }
   for(const [label,status] of [['Điều tra','INVESTIGATING'],['Đã xử lý','RESOLVED']]){
      button(label).click();await wait(()=>el('list').textContent.includes(status));check(true,status);
   }
   el('body').value='demo';await analyze();await wait(()=>button('Bỏ qua'));button('Bỏ qua').click();await wait(()=>el('list').textContent.includes('DISMISSED'));check(true,'DISMISSED');
   fail=true;el('body').value='retry';await analyze();check(el('body').value==='retry'&&el('result').textContent.includes('429'),'429 retry preserved');
   click('login');await wait(()=>!el('login').disabled);
   check(!el('alias').value&&!el('created').textContent&&el('provision').hidden,'logout clears account form');
   document.title='PASS SOC';lines.textContent+='ALL PASSED';
 }catch(error){document.title='FAIL SOC';lines.textContent+='FAIL '+error.message}
}
if(process.argv.includes('--serve')){
 const page='<!doctype html><meta charset=utf-8><title>UI fixture</title><h1>Local SOC UI test · mock API</h1><pre></pre><iframe width="1280" height="960" src="/fixture"></iframe><script>document.querySelector("iframe").addEventListener("load",'+exercise.toString()+')</script>';
 const service=http.createServer((req,res)=>{
   if(req.method!=='GET'||!['/','/fixture'].includes(req.url)){res.writeHead(404);res.end();return}
   res.setHeader('Content-Type','text/html;charset=utf-8');res.setHeader('Cache-Control','no-store');
   res.setHeader('Content-Security-Policy',"default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'none'; base-uri 'none'");
   res.end(req.url==='/'?page:html);
 });
 const port=Number(process.env.SOC_TEST_PORT||18193);
 service.listen(port,'127.0.0.1',()=>console.log('http://127.0.0.1:'+port+'/'));
 setTimeout(()=>service.close(),900000).unref();
}
