// Node 22+. Inspect repository packages referenced in a Tsumugi backup.
// Only metadata and bytecode are read. Nothing from a package is executed.
const fs=require('node:fs/promises'),path=require('node:path');
const crypto=require('node:crypto');
const repos=require('../../web/repositories.js'),converter=require('../../web/converter.js');
const max=24*1024*1024;
async function bytes(url,limit=max){
 const opts={redirect:'manual',credentials:'omit',signal:AbortSignal.timeout(20000)};
 const original=new URL(url);
 let res=await fetch(original,opts);
 if([301,302,303,307,308].includes(res.status)){
  const location=res.headers.get('location');await res.body?.cancel();
  if(!location)throw Error('Redirecionamento sem destino.');
  const target=new URL(location,original);
  if(original.origin!=='https://github.com'||!/^\/[^/]+\/[^/]+\/releases\/download\/.+\.apk$/i.test(original.pathname)||
     target.origin!=='https://release-assets.githubusercontent.com'||!target.pathname.startsWith('/github-production-release-asset/')||target.username||target.password||target.hash)throw Error('Redirecionamento não autorizado.');
  res=await fetch(target,{...opts,redirect:'error'});
 }
 if(!res.ok)throw Error('HTTP '+res.status);
 if(Number(res.headers.get('content-length'))>limit)throw Error('Limite de tamanho');
 const reader=res.body.getReader(),chunks=[];let size=0;
 try{for(;;){const {done,value}=await reader.read();if(done)break;
  size+=value.length;if(size>limit)throw Error('Limite de tamanho');chunks.push(value)
 }}finally{await reader.cancel().catch(()=>{})}
 return Buffer.concat(chunks);
}
const message=e=>String(e.cause?.code||e.message||e).slice(0,200);
function complete(rule){
 return !!(rule?.name&&Number.isSafeInteger(rule.version)&&rule.version>0&&
 ['manga','anime','movie','series'].includes(rule.type)&&/^https:\/\//i.test(rule.baseUrl||'')&&
 rule.search?.path?.includes('{query}')&&rule.search?.selector&&rule.search?.title&&
 (rule.type==='movie'&&!rule.chapters||rule.chapters?.selector)&&rule.pages?.selector);
}
async function run(backup,out){
 const items=repos.backup(JSON.parse((await fs.readFile(backup,'utf8')).replace(/^\uFEFF/,'')));
 if(!items)throw Error('Arquivo não é um backup do Tsumugi.');
 await fs.mkdir(out,{recursive:true});
 const report=[];
 async function save(){await fs.writeFile(path.join(out,'report.json'),JSON.stringify(report,null,2)+'\n')}
 async function analyze(entry,pkg,lang=[]){
  const row={pkg,name:entry.name,version:entry.version,languages:lang};
  try{
   const data=await bytes(entry.url),hash=crypto.createHash('sha256').update(data).digest('hex');
   row.sha256=hash;
   const result=await converter.inspect(data);
   row.scanned=result.scanned;row.rules=result.found.length;row.notes=result.notes;
   row.status=result.found.some(complete)?'draft-complete':result.found.length?'draft-incomplete':'no-static-rules';
   // Multiple language drafts need manual validation and selection.
   for(const [i,rule] of result.found.entries()){
    await fs.writeFile(path.join(out,pkg+'.'+hash.slice(0,12)+'.'+(i+1)+'.tsumugi.json'),JSON.stringify(rule,null,2));
   }
  }catch(e){row.status='error';row.error=message(e)}
  report.push(row);console.log(pkg+': '+row.status);await save();
 }
 for(const repo of items){
  if(repo.kind==='repo'){
   let index;
   try{index=await repos.index(repo.url,bytes)}catch(e){
    for(const [pkg,languages] of Object.entries(repo.selected))report.push({pkg,languages,status:'index-unavailable',error:message(e)});
    console.log(repo.name+': '+message(e));await save();continue;
   }
   for(const m of repos.match(repo,index)){
    if(m.entry)await analyze(m.entry,m.pkg,m.languages);
    else{report.push({pkg:m.pkg,languages:m.languages,status:m.ambiguous?'ambiguous':'not-found'});await save()}
   }
  }else if(repo.kind==='stremio'){
   const row={name:repo.name,kind:'stremio'};
   try{
    const u=new URL(repo.url);
    if(!u.pathname.endsWith('/manifest.json')||u.search)throw Error('URL de manifesto incompatível.');
    const r=await fetch(u,{redirect:'error',signal:AbortSignal.timeout(17000),headers:{Origin:'https://example.org'}});
    if(!r.ok)throw Error('HTTP '+r.status);
    const body=await r.text();
    if(body.length>1024*1024)throw Error('Manifesto grande demais.');
    const manifest=JSON.parse(body),cors=r.headers.get('access-control-allow-origin');
    row.catalogs=Array.isArray(manifest.catalogs)?manifest.catalogs.filter(c=>['movie','series','anime'].includes(c.type)).length:0;
    row.stream=Array.isArray(manifest.resources)&&manifest.resources.some(r=>(r.name||r)==='stream');
    row.cors=cors==='*'?'wildcard':cors==='https://example.org'?'test-origin':'not-verified';
    row.status=(row.catalogs||row.stream)?'manifest-recognized':'manifest-incompatible';
   }catch(e){row.status='manifest-unavailable';row.error=message(e)}
   report.push(row);console.log(repo.name+': '+row.status);await save();
  }else if(repo.kind==='jar'){
   const id='jar-'+crypto.createHash('sha256').update(repo.url).digest('hex').slice(0,12);
   await analyze(repo,id);
  }else{report.push({name:repo.name,status:'unsupported'});await save()}
 }
 console.log('Relatório: '+path.join(out,'report.json'));
}
if(require.main===module){
 if(process.argv.length!==4){console.error('Uso: node tools/extensions/audit.cjs backup.json pasta-de-saida');process.exitCode=1}
 else run(process.argv[2],process.argv[3]).catch(e=>{console.error(message(e));process.exitCode=1});
}
module.exports={run,complete};
