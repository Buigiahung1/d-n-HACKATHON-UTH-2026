// Fixed replies: incoming text, model explanation and API suggestions never become commands.
export const REPLIES = Object.freeze({
  REFUSE_SENSITIVE_REQUEST: 'Tôi không cung cấp mã xác thực hoặc mật khẩu qua tin nhắn. Tôi sẽ xác minh qua kênh chính thức.',
  VERIFY_PAYMENT: 'Tôi cần xác minh độc lập danh tính và thông tin giao dịch trước khi quyết định.',
  VERIFY_LINK_RISK: 'Tôi chưa xác minh được đường dẫn này nên sẽ không mở hoặc nhập thông tin.',
  VERIFY_LINK: 'Tôi chưa xác minh được đường dẫn này nên sẽ không mở hoặc nhập thông tin.'
});
const ACTIONS=new Set([...Object.keys(REPLIES),'VERIFY_MESSAGE','REVIEW_SMS_SIGNAL','REVIEW_SAFETY_WARNING','NO_FLAG']);
export async function analyzeLocal(text,port,token,fetcher=fetch){
  if(!Number.isInteger(port)||port<1||port>65535||typeof token!=='string'||token.length<24)throw Error('configuration');
  const r=await fetcher(`http://127.0.0.1:${port}/analyze`,{method:'POST',redirect:'error',headers:{'Content-Type':'application/json',Authorization:`Bearer ${token}`},body:JSON.stringify({text}),signal:AbortSignal.timeout(5000)});
  if(!r.ok)throw Error('analysis unavailable');const d=await r.json();
  if(!d||!ACTIONS.has(d.action)||!Array.isArray(d.evidence)||!d.models||typeof d.models!=='object'||d.auto_send!==false)throw Error('invalid response');
  return d;
}
export function newHandler({userType,analyze,send,report,auto=false,replyUnverified=false,now=Date.now,cooldown=15000,limit=20}){
  let active=null,stopped=false,busy=false,total=0,last=-Infinity;const seen=new Map();
  return {arm(id){if(stopped||active!==null||typeof id!=='string'||!id)throw Error('already armed or invalid');active=id;},stop(){stopped=true;active=null;},async message(m){
    if(stopped||active===null||!m||m.isSelf||m.type!==userType||String(m.threadId)!==active||typeof m.data?.content!=='string'||!m.data?.msgId)return {status:'ignored'};
    const t=now();for(const [k,exp] of seen)if(exp<=t)seen.delete(k);const id=String(m.data.msgId);
    if(seen.has(id)||seen.size>=500)return {status:'ignored'};if(busy){report({status:'busy_no_send'});return {status:'busy_no_send'};}
    seen.set(id,t+600000);busy=true;let result;
    try{
      if(m.data.content.length>8000||!m.data.content.trim())throw Error('size');result=await analyze(m.data.content);
      if(!result||!ACTIONS.has(result.action)||result.auto_send!==false)throw Error('schema');
      const action=result.action;let status='analyzed_no_send';
      const allowed=Object.hasOwn(REPLIES,action)&&(action!=='VERIFY_LINK'||replyUnverified);
      if(auto&&allowed&&!stopped&&active!==null){
        if(total>=limit||now()-last<cooldown)status='rate_limited_no_send';
        else{last=now();total++;try{await send(REPLIES[action],active,userType);status='sent_sdk_ack';}catch{status='send_failed_no_retry';}}
      }
      const rec={status,action,model_used:Boolean(result.models?.vnphish_lr),phobert_used:Boolean(result.models?.phobert),url_v3_used:!!result.links_checked?.some(v=>v.v3),elapsed_ms:now()-t};report(rec);return rec;
    }catch{const rec={status:'analysis_failed_no_send'};report(rec);return rec;}finally{busy=false;}
  }};
}
