// Package local rendered pages as JPEG streams; no browser, shell or network.
const fs=require('node:fs'), path=require('node:path');
function assemble(name,ids,w,h,width,height){
 const chunks=[],offsets=[0];let len=0;
 function add(bytes){const b=Buffer.from(bytes,'latin1');chunks.push(b);len+=b.length}
 function obj(id,body,stream){
   offsets[id]=len;add(id+' 0 obj\n'+body);
   if(stream){add('\nstream\n');add(stream);add('\nendstream')}
   add('\nendobj\n');
 }
 add('%PDF-1.4\n%\xe2\xe3\xcf\xd3\n');
 obj(1,'<< /Type /Catalog /Pages 2 0 R >>');
 obj(2,'<< /Type /Pages /Count '+ids.length+' /Kids ['+ids.map((_,i)=>(3+i*3)+' 0 R').join(' ')+'] >>');
 ids.forEach((id,i)=>{
   const n=3+3*i,buf=fs.readFileSync(path.join(process.argv[2],id+'.jpg'));
   const cmd='q '+w+' 0 0 '+h+' 0 0 cm /Im Do Q';
   obj(n,`<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${w} ${h}] /Resources << /XObject << /Im ${n+1} 0 R >> >> /Contents ${n+2} 0 R >>`);
   obj(n+1,`<< /Type /XObject /Subtype /Image /Width ${width} /Height ${height} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${buf.length} >>`,buf);
   obj(n+2,'<< /Length '+cmd.length+' >>',cmd);
 });
 const start=len;add('xref\n0 '+offsets.length+'\n0000000000 65535 f \n');
 for(const x of offsets.slice(1))add(String(x).padStart(10,'0')+' 00000 n \n');
 add('trailer\n<< /Size '+offsets.length+' /Root 1 0 R >>\nstartxref\n'+start+'\n%%EOF\n');
 const suffix=['paired','v7','v7-final'].includes(process.argv[3])?'-'+process.argv[3]:'';
 fs.writeFileSync(path.join(__dirname,name+'-uth'+suffix+'.pdf'),Buffer.concat(chunks),{flag:'wx'});
}
assemble('poster',[0],841.89,1190.55,2970,4200);
assemble('slides',Array.from({length:12},(_,i)=>i+1),960,540,2400,1350);
