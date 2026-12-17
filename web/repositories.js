'use strict';
// Package metadata only. No class loading or script evaluation.
const TsumugiRepos=(()=>{
 const max=24*1024*1024,utf=new TextDecoder();
 const check=(ok,msg)=>{if(!ok)throw Error(msg)};
 function secure(value,base){
  check(typeof value==='string'&&value.trim(),'URL ausente.');
  const u=new URL(value,base);
  check(u.protocol==='https:'&&!u.username&&!u.password&&!u.hash,'URL HTTPS inválida.');
  return u.href;
 }
 function backup(data){
  if(!data||Array.isArray(data)||!Array.isArray(data.extensions)||!Number.isInteger(data.schemaVersion))return null;
  const keys=Array.isArray(data.enabledRepoKeys)?data.enabledRepoKeys.filter(x=>typeof x==='string'):[];
  check(data.extensions.length<=2000&&keys.length<=16000,'Backup com fontes demais.');
  const entries=[];
  for(const x of data.extensions){
   if(!x||x.enabled===false||typeof x.id!=='string')continue;
   let url;try{url=secure(x.url)}catch{continue}
   const name=String(x.name||x.id);
   if(['MIHON_REPO','ANIKKU_REPO'].includes(x.kind)){
    const selected=new Map();
    for(const key of keys){
     if(!key.startsWith(x.id+':'))continue;
     const [pkg,...suffix]=key.slice(x.id.length+1).split(':');
     if(!/^[\w.]+$/.test(pkg))continue;
     if(!selected.has(pkg))selected.set(pkg,[]);
     selected.get(pkg).push(suffix.join(':'));
    }
    entries.push({name,url,kind:'repo',selected:Object.fromEntries(selected)});
   }else if(x.kind==='STREMIO')entries.push({name,url,kind:'stremio'});
   else if(x.kind==='PARSER_JAR')entries.push({name,url,kind:'jar'});
   else entries.push({name,kind:'unsupported'});
  }
  return entries;
 }
 function fields(bytes){
  let pos=0,count=0;const result=new Map();
  function varint(){
   let n=0n;
   for(let k=0;k<10;k++){
    check(pos<bytes.length,'Protobuf truncado.');
    const b=bytes[pos++];n|=BigInt(b&127)<<BigInt(7*k);
    if(!(b&128)){check(k<9||b<=1,'Varint inválido.');return n}
   }
   throw Error('Varint inválido.');
  }
  while(pos<bytes.length){
   check(++count<=100000,'Índice com campos demais.');
   const key=varint(),id=Number(key>>3n),wire=Number(key&7n);
   check(id>0&&id<=536870911,'Campo inválido.');
   let value;
   if(wire===0)value=varint();
   else if(wire===2){
    const length=Number(varint());check(Number.isSafeInteger(length)&&length<=bytes.length-pos,'Campo truncado.');
    value=bytes.subarray(pos,pos+length);pos+=length;
   }else if(wire===1||wire===5){pos+=wire===1?8:4;check(pos<=bytes.length,'Campo truncado.');continue}
   else throw Error('Tipo Protobuf não suportado.');
   if(!result.has(id))result.set(id,[]);
   result.get(id).push(value);
  }
  return result;
 }
 const first=(m,k)=>m.get(k)?.[0];
 const str=(m,k)=>first(m,k) instanceof Uint8Array?utf.decode(first(m,k)):'';
 function unpackList(bytes){
  return (fields(bytes).get(1)||[]).map(raw=>{
   const m=fields(raw),r=fields(first(m,3)||new Uint8Array());
   return {name:str(m,1),packageName:str(m,2),resources:{apkUrl:str(r,1)},
    versionName:str(m,6),versionCode:String(first(m,5)||''),sources:(m.get(8)||[]).map(raw=>{
     const src=fields(raw);return {id:String(first(src,1)||''),name:str(src,2),language:str(src,3),homeUrl:str(src,4)};
    })};
  });
 }
 async function decompress(bytes){
  if(!(bytes[0]===31&&bytes[1]===139))return bytes;
  const reader=new Blob([bytes]).stream().pipeThrough(new DecompressionStream('gzip')).getReader(),chunks=[];
  let total=0;
  try{for(;;){
   const {done,value}=await reader.read();if(done)break;
   total+=value.length;check(total<=max,'Índice expandido excede 24 MiB.');chunks.push(value);
  }}finally{await reader.cancel().catch(()=>{})}
  return new Uint8Array(await new Blob(chunks).arrayBuffer());
 }
 function normalize(list,base){
  check(Array.isArray(list)&&list.length<=16000,'Formato ou tamanho de catálogo inválido.');
  return list.flatMap(x=>{
   if(!x||typeof x!=='object')return [];
   const pkg=x.packageName||x.pkg;
   let path=x.resources?.apkUrl||x.apk;
   if(typeof pkg!=='string'||!/^[\w.]+$/.test(pkg)||typeof path!=='string'||!path)return [];
   if(/Outdated App|Update to Mihon/i.test(x.name||''))return [];
   if(!x.resources?.apkUrl&&!/^https:/i.test(path))path='apk/'+path.replace(/^\/+/,'');
   else if(!/^https:/i.test(path))path=path.replace(/^\/+/,'');
   try{return [{pkg,name:String(x.name||pkg),version:String(x.versionName||x.version||x.versionCode||''),url:secure(path,base),languages:(Array.isArray(x.sources)?x.sources:[]).slice(0,300).map(s=>String(s?.language||s?.lang||'')).filter(Boolean),sourceInfo:(Array.isArray(x.sources)?x.sources:[]).slice(0,300).map(s=>({name:String(s?.name||''),lang:String(s?.language||s?.lang||''),home:typeof s?.homeUrl==='string'?s.homeUrl:typeof s?.baseUrl==='string'?s.baseUrl:''}))}]}catch{return []}
  });
 }
 async function index(start,fetchBytes){
  const visited=new Set();
  async function visit(url,depth=0,base=url){
   check(depth<=3&&!visited.has(url),'Redirecionamento excessivo no índice.');
   visited.add(url);
   let bytes=await fetchBytes(url,max);
   check(bytes.length>0&&bytes.length<=max,'Tamanho do índice inválido.');
   bytes=await decompress(bytes);
   // Protobuf store field 1 starts with 0x0a, so only inspect JSON's opening token.
   let p=0;if(bytes[0]===239&&bytes[1]===187&&bytes[2]===191)p=3;
   while(p<bytes.length&&[9,10,13,32].includes(bytes[p]))p++;
   let list,redirect,raw,isListRedirect=false;
   if(bytes[p]===91||bytes[p]===123){try{raw=JSON.parse(utf.decode(bytes))}catch{}}
   if(raw){
    if(Array.isArray(raw))list=raw;
    else{
     list=raw.extensionList?.extensions||raw.extensions;
     redirect=raw.index_v2||raw.indexV2||raw.extensionListUrl;
     isListRedirect=!raw.index_v2&&!raw.indexV2&&!!raw.extensionListUrl;
     if(!list&&!redirect&&raw.meta)redirect='index.pb';
    }
   }else{
    const root=fields(bytes),embedded=first(root,101);
    redirect=str(root,102);isListRedirect=!!redirect;
    if(embedded instanceof Uint8Array)list=unpackList(embedded);
    else if(!redirect)list=unpackList(bytes);
   }
   if(redirect){const next=secure(redirect,new URL('.',url).href);return visit(next,depth+1,isListRedirect?base:next);}
   const normalized=normalize(list,new URL('.',base).href);
   if(!normalized.length&&depth===0&&/index(?:\.min)?\.json$/i.test(new URL(url).pathname)){
    return visit(secure('index.pb',url),depth+1);
   }
   check(normalized.length,'Nenhum pacote reconhecido no repositório.');
   return normalized;
  }
  return visit(secure(start));
 }
 function match(repo,packages){
  const selected=Object.entries(repo.selected||{});
  return selected.map(([pkg,languages])=>{
   const candidates=packages.filter(x=>x.pkg===pkg);
   return {pkg,languages,entry:candidates.length===1?candidates[0]:null,ambiguous:candidates.length>1};
  });
 }
 return {backup,index,match};
})();
if(typeof module!=='undefined')module.exports=TsumugiRepos;
