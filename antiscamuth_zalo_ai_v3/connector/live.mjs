// Test-only personal-account connector, explicit one-thread enrollment. No history access.
import {randomBytes} from 'node:crypto';
import {createRequire} from 'node:module';
import {pathToFileURL,fileURLToPath} from 'node:url';
import {resolve,dirname,join} from 'node:path';
import {mkdtemp,writeFile,rm,appendFile,mkdir} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {createInterface} from 'node:readline/promises';
import {newHandler,analyzeLocal} from './policy.mjs';
const home=dirname(fileURLToPath(import.meta.url));
const port=Number(process.env.ANTISCAM_PORT||8004), token=process.env.ANTISCAM_LOCAL_TOKEN||'';
const auto=process.argv.includes('--auto-test');const unverified=process.argv.includes('--reply-unverified');
if(process.env.ANTISCAM_TEST_CONSENT!=='YES'||token.length<24)throw Error('Explicit test account consent and local token required');
const health=await fetch(`http://127.0.0.1:${port}/health`,{signal:AbortSignal.timeout(5000)}).then(r=>{if(!r.ok)throw Error('API unhealthy');return r.json()});
if(health.version!=='3.0-research')throw Error('Wrong API version');
const src=process.env.ANTISCAM_ZALO_PACKAGE_ROOT;const req=createRequire(src?join(resolve(src),'package.json'):import.meta.url);
const imported=await import(pathToFileURL(req.resolve('zca-js')).href);
const {Zalo,ThreadType,LoginQRCallbackEventType:QR}=imported.Zalo?imported:imported.default;
const zalo=new Zalo({selfListen:false,logging:false});const dir=await mkdtemp(join(tmpdir(),'antiscam-login-'));let api,handler,abort;let done=false;
const proof=join(home,'..','local_evidence');await mkdir(proof,{recursive:true});const out=join(proof,`zalo-${Date.now()}.jsonl`);
const log=(v)=>{const row={transport:'zca-js-live-connector',mode:auto?'opt_in_auto_test':'shadow_test',...v};console.log(JSON.stringify(row));appendFile(out,JSON.stringify(row)+'\n',{encoding:'utf8'}).catch(()=>console.error('Evidence write failed'));};
const clean=async()=>{if(done)return;done=true;handler?.stop();try{abort?.();api?.listener.stop();}catch{};await rm(dir,{recursive:true,force:true});};
process.once('SIGINT',async()=>{await clean();process.exit(0);});
try{
  console.log('Use only your separate consenting test account. QR is private; do not share or commit it.');
  api=await zalo.loginQR({},async ev=>{
    abort=ev.actions?.abort;
    if(ev.type===QR.QRCodeGenerated){const raw=String(ev.data.image).replace(/^data:image\/[^;]+;base64,/,''),p=join(dir,'qr.png');await writeFile(p,Buffer.from(raw,'base64'));console.log('Open private QR image locally:',p);}
    else if(ev.type===QR.QRCodeScanned){console.log('Confirm login on your phone.');}
    else if(ev.type===QR.QRCodeExpired){ev.actions.retry();}
    else if(ev.type===QR.QRCodeDeclined){ev.actions.abort();}
  });
  await rm(dir,{recursive:true,force:true});log({status:'sdk_login_resolved',phobert_enabled:health.phobert_enabled===true});
  const nonce='UTH-CONSENT-'+randomBytes(12).toString('hex');console.log('Send this private enrollment text from ONE consenting test contact:',nonce);
  handler=newHandler({userType:ThreadType.User,analyze:t=>analyzeLocal(t,port,token),send:(text,thread,type)=>api.sendMessage(text,thread,type),report:log,auto,replyUnverified:unverified});let enrolled=false,enrolling=false;
  api.listener.on('message',async m=>{
    if(done||m.isSelf||m.type!==ThreadType.User||typeof m.data?.content!=='string')return;
    if(!enrolled){if(enrolling||m.data.content!==nonce||!m.threadId)return;enrolling=true;const rl=createInterface({input:process.stdin,output:process.stdout});try{const answer=await rl.question('Confirm this is your consenting test contact. Type ARM to allow this one thread: ');if(answer==='ARM'&&!done){handler.arm(String(m.threadId));enrolled=true;log({status:'one_thread_armed'});}}finally{rl.close();enrolling=false;}return;}
    await handler.message(m);
  });
  api.listener.on('connected',()=>log({status:'listener_connected'}));api.listener.on('disconnected',()=>{handler.stop();log({status:'listener_disconnected_disarmed'});});api.listener.on('error',()=>{handler.stop();log({status:'listener_error_disarmed'});});
  api.listener.start({retryOnClose:false});
}catch(error){
  console.error('Zalo login/listener failed; no message sent automatically.',
    String(error?.name||'Error'),String(error?.code||'unknown'),
    String(error?.message||'').replace(/https?:\/\/\S+/g,'[url]').slice(0,120));
  await clean();process.exitCode=1;
}
