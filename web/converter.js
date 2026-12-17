'use strict';
// Static inspection only. Never load a class, unpack to disk or execute package code.
const TsumugiConverter=(()=>{
 const utf=new TextDecoder(), max=24*1024*1024;
 function need(ok,msg='Pacote truncado ou inválido.'){if(!ok)throw Error(msg)}
 function view(b){
  const d=new DataView(b.buffer,b.byteOffset,b.byteLength);
  return {u2:i=>d.getUint16(i,true),u4:i=>d.getUint32(i,true),slice:(i,n)=>{
   need(i>=0&&n>=0&&i+n<=b.length);return b.subarray(i,i+n);
  }};
 }
 const crcTable=Array.from({length:256},(_,x)=>{
  for(let i=0;i<8;i++)x=x&1?(x>>>1)^0xedb88320:x>>>1;
  return x;
 });
 function crc(bytes){
  let c=-1;for(const x of bytes)c=(c>>>8)^crcTable[(c^x)&255];return (c^-1)>>>0;
 }
 async function archive(bytes){
  const {u2,u4,slice}=view(bytes);
  let end=bytes.length-22;
  while(end>=Math.max(0,bytes.length-65557)&&u4(end)!==0x06054b50)end--;
  need(end>=0&&u4(end)===0x06054b50,'O arquivo não é um ZIP, APK ou JAR válido.');
  let p=u4(end+16),sum=0;
  const count=u2(end+10),list=[];
  need(count<=16000,'Pacote com entradas demais.');
  for(let i=0;i<count;i++){
   need(u4(p)===0x02014b50);
   const name=utf.decode(slice(p+46,u2(p+28))),offset=u4(p+42),size=u4(p+24),packed=u4(p+20),method=u2(p+10),hash=u4(p+16);
   p+=46+u2(p+28)+u2(p+30)+u2(p+32);
   if(!/(\.class$|^classes\d*\.dex$|(?:^|\/)tsumugi\.json$|\.tsumugi\.json$)/i.test(name))continue;
   sum+=size;need(sum<=max&&list.length<4000,'O conteúdo descompactado excede o limite.');
   need(u4(offset)===0x04034b50&&!(u2(offset+6)&1)&&[0,8].includes(method),'Compressão ou criptografia não suportada.');
   const data=slice(offset+30+u2(offset+26)+u2(offset+28),packed);
   let out=data;
   if(method===8){
    const reader=new Blob([data]).stream().pipeThrough(new DecompressionStream('deflate-raw')).getReader();
    out=new Uint8Array(size);let pos=0;
    for(;;){
     const {done,value}=await reader.read();if(done)break;
     need(pos+value.length<=size);out.set(value,pos);pos+=value.length;
    }
    need(pos===size);
   }
   need(out.length===size&&crc(out)===hash,'Arquivo corrompido (CRC).');
   list.push({name,out});
  }
  return list;
 }
 const fields={
  getName:'name',name:'name',getBaseUrl:'baseUrl',baseUrl:'baseUrl',getLang:'language',lang:'language',
  searchPath:'path',getSearchPath:'path',searchMangaSelector:'selector',searchAnimeSelector:'animeSelector',
  searchSelector:'selector',titleSelector:'title',coverSelector:'cover',linkSelector:'link',
  chapterListSelector:'chapters',episodeListSelector:'episodes',pageListSelector:'pages',imageSelector:'pages',
  videoListSelector:'videos',videoSelector:'videos',getTsumugiJson:'json',tsumugiJson:'json'
 };
 function assign(map,name,value){
  if(Object.hasOwn(fields,name)&&typeof value==='string'&&value.length<=65536)map[fields[name]]=value;
 }
 // JVM constant pool, ConstantValue fields, and ldc[_w] / areturn getters.
 function jvm(b){
  const d=new DataView(b.buffer,b.byteOffset,b.byteLength),pool=[],out={};
  let p=0;
  const byte=()=>d.getUint8(p++),short=()=>{p+=2;return d.getUint16(p-2)},int=()=>{p+=4;return d.getUint32(p-4)};
  need(int()===0xcafebabe);p+=4;
  const count=short();
  for(let i=1;i<count;i++){
   const tag=byte();
   if(tag===1){const n=short();pool[i]=utf.decode(b.subarray(p,p+n));p+=n}
   else if(tag===8)pool[i]={str:short()};
   else if(tag===5||tag===6){p+=8;i++}
   else if([7,16,19,20].includes(tag))p+=2;
   else if(tag===15)p+=3;
   else {need([3,4,9,10,11,12,17,18].includes(tag));p+=4}
  }
  p+=6;const interfaceCount=short();p+=interfaceCount*2;
  for(let block=0;block<2;block++){
   const members=short();
   for(let i=0;i<members;i++){
    p+=2;const name=pool[short()];p+=2;
    const attrs=short();
    for(let j=0;j<attrs;j++){
     const key=pool[short()],len=int(),end=p+len;need(end<=b.length);
     if(key==='ConstantValue'&&len===2)assign(out,name,pool[pool[short()]?.str]);
     if(key==='Code'){
      p+=4;const n=int(),op=byte();
      if((op===18&&n===3)||(op===19&&n===4)){
       const index=op===18?byte():short();
       if(byte()===176)assign(out,name,pool[pool[index]?.str]);
      }
     }
     p=end;
    }
   }
  }
  return [out];
 }
 // DEX class_data_item, encoded static strings and constant-return method bodies.
 function dex(b){
  const {u2,u4}=view(b);need(utf.decode(b.subarray(0,4))==='dex\n');
  const strings=[],classes=[],methods=u4(92),fieldsOffset=u4(84);
  let p=0;
  function leb(){
   let n=0;
   for(let i=0;i<5;i++){need(p<b.length);const v=b[p++];n+=(v&127)*2**(7*i);if(v<128)return n}
   throw Error('Índice DEX inválido.');
  }
  need(u4(56)<=300000&&u4(96)<=30000);
  let budget=2*max,members=500000;
  for(let i=0;i<u4(56);i++){
   p=u4(u4(60)+4*i);leb();const end=b.indexOf(0,p);need(end>=p&&(budget-=end-p)>=0);strings.push(utf.decode(b.subarray(p,end)));
  }
  for(let i=0;i<u4(96);i++){
   const def=u4(100)+i*32,map={},values=u4(def+28);p=u4(def+24);
   if(!p)continue;
   const counts=[leb(),leb(),leb(),leb()],staticNames=[];
   for(let k=0;k<4;k++){
    let index=0;need(counts[k]<=65536&&(members-=counts[k])>=0);
    for(let j=0;j<counts[k];j++){
     index+=leb();leb();
     if(k===0)staticNames.push(strings[u4(fieldsOffset+8*index+4)]);
     if(k<2)continue;
     const code=leb();if(!code)continue;
     const name=strings[u4(methods+8*index+4)],a=code+16,n=u4(code+12);
     if(!Object.hasOwn(fields,name))continue;
     if((b[a]===26&&n===3)||(b[a]===27&&n===4)){
      if(b[a+2*n-2]===17&&b[a+2*n-1]===b[a+1])assign(map,name,strings[n===3?u2(a+2):u4(a+2)]);
     }
    }
   }
   if(values){
    p=values;const n=leb();need(n<=staticNames.length);
    for(let j=0;j<n;j++){
     const tag=b[p++],type=tag&31,size=1+(tag>>5);
     if(type===28||type===29)break;
     if(type>=30)continue;
     let value=0;for(let x=0;x<size;x++)value+=b[p++]*256**x;
     if(type===23)assign(map,staticNames[j],strings[value]);
    }
   }
   if(Object.keys(map).length)classes.push(map);
  }
  return classes;
 }
 function convert(m){
  if(m.json)return JSON.parse(m.json);
  const video=!!(m.animeSelector||m.episodes||m.videos);
  return {name:m.name||'',version:1,type:video?'anime':'manga',language:m.language||'',
   baseUrl:m.baseUrl||'',search:{path:m.path||'',selector:m.selector||m.animeSelector||'',title:m.title||'',link:m.link||'',cover:m.cover||''},
   chapters:{selector:m.chapters||m.episodes||''},pages:{selector:m.pages||m.videos||''}};
 }
 async function inspect(bytes){
  need(bytes.length<=max,'O pacote ultrapassa 24 MB.');
  const entries=await archive(bytes),found=[],notes=[];
  let scanned=0;
  for(const {name,out} of entries){
   try{
    if(name.endsWith('.json'))found.push(JSON.parse(utf.decode(out)));
    else{
     scanned++;
     const maps=name.endsWith('.dex')?dex(out):jvm(out);
     for(const m of maps){
      if(found.length>=80)break;
      if(m.json||m.selector||m.animeSelector||m.chapters||m.episodes||m.path)found.push(convert(m));
     }
    }
   }catch{notes.push('Não foi possível interpretar '+name.slice(0,100))}
  }
  if(!found.length)notes.push('Nenhuma regra estática reconhecida. Métodos dinâmicos, código nativo e classes ofuscadas precisam de adaptação.');
  return {found:found.slice(0,80),notes:notes.slice(0,6),scanned};
 }
 return {inspect};
})();
if(typeof module!=='undefined')module.exports=TsumugiConverter;
else if(typeof document==='undefined')self.onmessage=async e=>{
 try{self.postMessage(await TsumugiConverter.inspect(new Uint8Array(e.data)))}
 catch(error){self.postMessage({error:error.message})}
};
