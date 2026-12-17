// Node 22+. Outputs are drafts. Review them in Tsumugi Web before use.
const fs=require('node:fs');
const {inspect}=require('../../web/converter.js');
async function main(){
 const file=process.argv[2];
 if(!file)throw Error('Uso: node tools/extensions/convert.cjs arquivo.apk');
 if(fs.statSync(file).size>24*1024*1024)throw Error('Limite de 24 MiB.');
 const {found,notes,scanned}=await inspect(fs.readFileSync(file));
 console.error(scanned+' arquivos de código analisados.');
 for(const note of notes)console.error(note);
 if(!found.length)process.exitCode=2;
 for(const [i,rule] of found.entries()){
  const path='draft-'+(i+1)+'.tsumugi.json';
  fs.writeFileSync(path,JSON.stringify(rule,null,2)+'\n',{flag:'wx'});
  console.log(path);
 }
}
main().catch(err=>{console.error(err.message);process.exitCode=1});
