// Real localhost HTTP; synthetic Zalo events and simulated transport only.
import assert from 'node:assert/strict';import {newHandler,analyzeLocal,REPLIES} from './policy.mjs';
const port=Number(process.env.ANTISCAM_PORT),token=process.env.ANTISCAM_LOCAL_TOKEN;
const sent=[],log=[];let t=100000;const h=newHandler({userType:0,analyze:s=>analyzeLocal(s,port,token),send:async(...a)=>sent.push(a),report:r=>log.push(r),auto:true,replyUnverified:true,now:()=>t});h.arm('fixture');
const cases=[['Vui lòng cung cấp mã OTP.','REFUSE_SENSITIVE_REQUEST',true],['Không cung cấp mã OTP cho bất kỳ ai.','REVIEW_SAFETY_WARNING',false],['Mai đi học lúc 7 giờ nhé.',null,false],['Kiểm tra https://example.invalid/','LINK',true],['Bạn chuyển tiền giúp tôi nhé.','VERIFY_PAYMENT',true]];
for(let i=0;i<cases.length;i++){const [text,a,expected]=cases[i],n=sent.length;t+=16000;const r=await h.message({type:0,isSelf:false,threadId:'fixture',data:{msgId:String(i),content:text}});assert.notEqual(r.status,'analysis_failed_no_send');if(a)assert.ok(a==='LINK'?r.action.startsWith('VERIFY_LINK'):r.action===a);assert.equal(sent.length-n,Number(expected));if(expected)assert.equal(sent.at(-1)[0],REPLIES[r.action]);}
console.log(JSON.stringify({status:'PASS',cases:cases.length,simulated_sends:sent.length,transport:'localhost HTTP + simulated Zalo send',live_zalo:false}));
