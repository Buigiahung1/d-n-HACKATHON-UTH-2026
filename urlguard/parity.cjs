// Host-side JavaScript tests; this does NOT constitute a native iOS device test.
const fs=require('fs'),vm=require('vm');
const root=process.cwd();
vm.runInThisContext(fs.readFileSync(root+'/ios/url-model-candidate.js','utf8'));
vm.runInThisContext(fs.readFileSync(root+'/ios/url-analyzer.js','utf8'));
const request=JSON.parse(fs.readFileSync(0,'utf8'));
if(request.mode==='urls') {
  process.stdout.write(JSON.stringify(request.urls.map(url=>{
    try{return {features:UrlGuard.extract(url,URL_MODEL_CANDIDATE).values,analysis:UrlGuard.analyze(url)};}
    catch(_){return {error:true};}
  })));
} else {
  const text=fs.readFileSync(root+'/ios/app.js','utf8');
  const start=text.indexOf('function normalizeModelText');
  const end=text.indexOf('\nfunction mask(',start);
  vm.runInThisContext(text.slice(start,end));
  const model=JSON.parse(fs.readFileSync(root+'/ios/sms-weights.json','utf8'));
  process.stdout.write(JSON.stringify(request.messages.map(body=>({text:preprocessForModel(body),probability:scoreWithLocalModel(body,model)}))));
}
