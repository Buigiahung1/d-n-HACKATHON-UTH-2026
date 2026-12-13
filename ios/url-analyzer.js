/* Offline candidate URL inference. Schema: url-lexical-v1; no network operations. */
(function (root) {
  'use strict';
  const shorteners = new Set(['bit.ly','tinyurl.com','t.co','goo.gl','shorturl.at','cutt.ly','is.gd','rebrand.ly','zalo.me']);
  function extract(raw, model) {
    if (typeof raw !== 'string' || !raw.trim() || raw.length > 4096) throw Error('invalid_length');
    raw = raw.trim();
    if (/[\s\\\p{C}]/u.test(raw)) throw Error('invalid_character');
    const scheme = /^[a-zA-Z][a-zA-Z0-9+.-]*:\/\//.test(raw);
    const core = raw.replace(/^[a-zA-Z][a-zA-Z0-9+.-]*:\/\//, '').replace(/^\/\//, '')
      .replace(/[^\x00-\x7f]/gu, c => encodeURIComponent(c));
    const url = new URL(scheme ? raw : 'https://' + raw.replace(/^\/\//,''));
    if (!['https:','http:'].includes(url.protocol)) throw Error('unsupported_scheme');
    let host = url.hostname.toLowerCase().replace(/\.$/,'').replace(/^\[|\]$/g,'');
    const ip = host.includes(':') || /^\d+\.\d+\.\d+\.\d+$/.test(host);
    // WHATWG rewrites unusual numeric hosts; reject rather than silently choosing a host.
    const authority = core.split(/[/?#]/)[0].split('@').pop();
    if (ip && !authority.includes('[') && authority.split(':')[0] !== host) throw Error('ambiguous_ip');
    if (!ip && (!host.includes('.') || host.length > 253 || host.split('.').some(p=>! /^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/.test(p)))) throw Error('invalid_host');
    const rules = new Set(model.psl_rules), labels=host.split('.');
    let size=1;
    for(let i=0;i<labels.length;i++) {
      const tail=labels.slice(i).join('.');
      if(rules.has('!'+tail)) { size=labels.length-i-1;break; }
      if(rules.has(tail) || (i+1<labels.length && rules.has('*.'+labels.slice(i+1).join('.')))) size=Math.max(size,labels.length-i);
    }
    const domain=ip?host:labels.slice(-Math.min(labels.length,size+1)).join('.');
    const suffix=ip?'':labels.slice(-size).join('.');
    const n=core.length, letters=(core.match(/[a-z]/gi)||[]).length, digits=(core.match(/[0-9]/g)||[]).length, special=n-letters-digits;
    const count=c=>core.split(c).length-1;
    const counts={};for(const c of core) counts[c]=(counts[c]||0)+1;
    const entropy=-Object.values(counts).reduce((sum,v)=>sum+(v/n)*Math.log2(v/n),0);
    // Extract path/query without WHATWG dot-segment or escape normalization.
    const rest=core.slice(core.indexOf(authority)+authority.length).split('#')[0];
    const q=rest.indexOf('?'), path=q<0?rest:rest.slice(0,q), query=q<0?'':rest.slice(q+1);
    return {values:[n,domain.length,+ip,suffix.length,ip?0:Math.max(0,labels.length-size-1),letters,digits,special,
      ...'=?&.-_'.split('').map(count),letters/n,digits/n,special/n,count('/'),entropy,path.replace(/^\/+|\/+$/g,'').length,query.length],
      host,domain,userinfo:core.split(/[/?#]/)[0].includes('@'),ip,idn:host.split('.').some(p=>p.startsWith('xn--')),shortener:shorteners.has(domain)};
  }
  function analyze(raw,model=root.URL_MODEL_CANDIDATE) {
    try {
      if(!model || model.extractor_version!=='url-lexical-v1') throw Error('model_unavailable');
      if(model.weights.length!==21 || ![...model.weights,model.intercept,model.threshold].every(Number.isFinite) || !(model.threshold>0&&model.threshold<1)) throw Error('model_invalid_values');
      const x=extract(raw,model);
      const z=model.intercept+x.values.reduce((s,v,i)=>s+v*model.weights[i],0);
      const score=1/(1+Math.exp(-Math.max(-700,Math.min(700,z))));
      const risk=score>=model.threshold?'HIGH':x.shortener?'INSUFFICIENT':'NO_SIGNAL';
      return {risk:risk==='NO_SIGNAL'?'INSUFFICIENT':risk,score,modelRisk:risk,check_status:'ran',engine:model.model_version,
        threat_type:'phishing_url',host:x.host,registrable_domain:x.domain,userinfo:x.userinfo,ip:x.ip,idn:x.idn,
        policy_version:'evidence-v1',limitations:['URLhaus chưa khả dụng; chưa kiểm tra malware_url.','Chưa phân giải chuyển hướng; chỉ phân tích chuỗi URL.',...(x.shortener?['Link rút gọn: chưa biết đích đến.']:[])],
        reason:risk==='HIGH'?'Model URL phát hiện dấu hiệu phishing.':'Chưa đủ căn cứ kết luận an toàn.'};
    } catch (_) {return {risk:'INSUFFICIENT',check_status:'error',engine:'url-unavailable',reason:'URL không hợp lệ hoặc model chưa khả dụng.'};}
  }
  function payment(text) {
    let valid=false;const fields={};
    try {
      if(text.length>4096 || !text.startsWith('000201') || /[^\x00-\x7f]/.test(text)) throw Error();
      let i=0;while(i<text.length) {
        const tag=text.slice(i,i+2), len=text.slice(i+2,i+4);i+=4;
        if(!/^\d{2}$/.test(tag)||!/^\d{2}$/.test(len)||+len<1||i+(+len)>text.length||tag in fields) throw Error();
        fields[tag]=text.slice(i,i+(+len));i+=+len;
      }
      let crc=65535;for(const c of text.slice(0,-4)) {crc^=c.charCodeAt(0)<<8;for(let k=0;k<8;k++) crc=((crc<<1)^((crc&32768)?0x1021:0))&65535;}
      valid=text.slice(-8,-4)==='6304' && fields['63'].toUpperCase()===crc.toString(16).toUpperCase().padStart(4,'0');
    } catch (_) {}
    return {risk:'INSUFFICIENT',check_status:'ran',engine:'emv-tlv-crc-v1',valid_structure_crc:valid,field_tags:Object.keys(fields).sort(),
      reason:valid?'QR đúng cấu trúc/CRC; chưa xác minh người nhận.':'QR thanh toán sai cấu trúc/CRC hoặc chưa hỗ trợ.'};
  }
  root.UrlGuard={extract,analyze,payment};
})(globalThis);
