const assert=require('node:assert/strict'),{gzipSync}=require('node:zlib');
const repos=require('../../web/repositories.js');
const {run}=require('./audit.cjs');
const fs=require('node:fs/promises'),path=require('node:path'),os=require('node:os');
function varint(n){n=BigInt(n);const a=[];while(n>127n){a.push(Number(n&127n)|128);n>>=7n}a.push(Number(n));return Buffer.from(a)}
function field(id,value){const b=Buffer.isBuffer(value)?value:Buffer.from(value);return Buffer.concat([varint(id*8+2),varint(b.length),b])}
function intField(id,value){return Buffer.concat([varint(id*8),varint(value)])}
const root='https://example.org/repo/index.pb',pkg='eu.kanade.tachiyomi.extension.all.fixture';
const backup={schemaVersion:4,extensions:[
 {id:'repo',name:'Fixture Repo',kind:'MIHON_REPO',url:root},
 {id:'stremio',name:'Fixture Stremio',kind:'STREMIO',url:'https://example.org/manifest.json'},
 {id:'old',name:'Disabled',kind:'STREMIO',url:'https://example.org/old/manifest.json',enabled:false}
],enabledRepoKeys:['repo:'+pkg+':pt-br','repo:missing']};
const ext=Buffer.concat([field(1,'Fixture'),field(2,pkg),field(3,field(1,'apk/test.apk')),field(6,'1.2'),field(8,Buffer.concat([intField(1,9007199254740995n),field(3,'pt-br')]))]);
const list=field(1,ext),store=Buffer.concat([field(1,'Fixture repo'),field(101,list)]);
const expected='https://example.org/repo/apk/test.apk';
async function main(){
 const entries=repos.backup(backup);
 assert.equal(entries.length,2);
 for(const bytes of [store,list,gzipSync(store),Buffer.from(JSON.stringify({extensionList:{extensions:[{packageName:pkg,resources:{apkUrl:'apk/test.apk'}}]}})),Buffer.from(JSON.stringify([{pkg,name:'Fixture',apk:'test.apk'}]))]){
  const packages=await repos.index(root,async()=>bytes);
  assert.equal(packages[0].url,expected);
  const matches=repos.match(entries[0],packages);
  assert.equal(matches.length,2);
  assert.equal(matches[0].entry.pkg,pkg);
  assert.equal(matches[1].entry,null);
 }
 const viaRedirect=await repos.index(root,async url=>url===root?Buffer.from(JSON.stringify({extensionListUrl:'lists/index.pb'})):list);
 assert.equal(viaRedirect[0].url,expected);
 await assert.rejects(repos.index(root,async()=>Buffer.from([255,255])));
 const tmp=await fs.mkdtemp(path.join(os.tmpdir(),'tsumugi-audit-'));
 const input=path.join(tmp,'backup.json');await fs.writeFile(input,JSON.stringify(backup));
 const apk=process.argv[2]?await fs.readFile(process.argv[2]):Buffer.from('invalid');
 const oldFetch=globalThis.fetch;
 try{
  globalThis.fetch=async(url)=>{
   if(String(url)===root)return new Response(store);
   if(String(url)===expected)return new Response(apk);
   if(String(url)==='https://example.org/manifest.json')return Response.json({resources:['stream']},{headers:{'access-control-allow-origin':'*'}});
   throw Error('Unplanned URL');
  };
  await run(input,tmp);
  const report=JSON.parse(await fs.readFile(path.join(tmp,'report.json'),'utf8'));
  assert.equal(report.length,3);
  assert.equal(report[0].status,process.argv[2]?'draft-complete':'error');
  assert.equal(report[1].status,'not-found');assert.equal(report[2].status,'manifest-recognized');
 }finally{globalThis.fetch=oldFetch}
 console.log('PASS JSON v1/v2, Protobuf store/list/gzip, backup filter, audit');
}
main().catch(e=>{console.error(e);process.exitCode=1});
