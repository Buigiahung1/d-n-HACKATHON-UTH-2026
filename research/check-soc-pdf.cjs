// Offline contract tests. Optional output is exclusively created for renderer checks.
const assert=require('node:assert/strict'), fs=require('node:fs'),vm=require('node:vm');
const src=fs.readFileSync(__dirname+'/../api/soc.html','utf8').split('<script>')[1].split('</script>')[0];
new vm.Script(src);
const ctx={crypto:require('node:crypto').webcrypto,TextEncoder,atob};
const block=src.slice(src.indexOf('function reportFields('),src.indexOf('// End offline report'));
vm.runInNewContext(block,ctx);
(async()=>{
 const row={created:1700000000,source:'sms',risk:'HIGH_RISK',status:'OPEN',saved:1,
   id:'PRIVATE-ID',codes:'PRIVATE-CODES',body:'PRIVATE-BODY'};
 const rows=Array.from({length:100},()=>row);
 rows[1]={...row,risk:'PRIVATE-RISK',source:'sms) Tj PRIVATE',status:'PRIVATE-STATUS'};
 const pdf=Buffer.from(ctx.reportPdf(rows)),txt=pdf.toString('ascii');
 assert(!txt.includes('PRIVATE'));assert(txt.includes('HIGH_RISK'));assert(txt.startsWith('%PDF-1.4'));
 assert.equal(txt.match(/\/Type \/Page\b/g).length,4);
 assert.equal(txt.match(/HIGH_RISK/g).length,99);assert.equal(txt.match(/UNKNOWN/g).length,3);
 assert.throws(()=>ctx.reportPdf([]));assert.throws(()=>ctx.reportPdf([...rows,row]));
 const start=+txt.match(/startxref\n(\d+)/)[1];assert.equal(txt.slice(start,start+4),'xref');
 const offsets=txt.slice(start).split('\n').slice(3);
 for(let i=0;offsets[i].endsWith(' n ');i++)assert(txt.slice(+offsets[i].slice(0,10)).startsWith((i+1)+' 0 obj'));
 const digest=await ctx.localHash(pdf);
 assert.equal(digest,require('node:crypto').createHash('sha256').update(pdf).digest('hex'));
 assert.notEqual(digest,await ctx.localHash(pdf.subarray(1)));
 assert(await ctx.matchEvidence({base64:pdf.toString('base64'),sha256:digest}));
 assert(!await ctx.matchEvidence({base64:'YWJj',sha256:digest}));
 if(process.argv[2])fs.writeFileSync(process.argv[2],pdf,{flag:'wx'});
 console.log('PASS: redaction, limits, pagination, xref, SHA-256, tamper, evidence');
})().catch(e=>{console.error(e);process.exitCode=1});
