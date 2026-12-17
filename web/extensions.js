'use strict';
const extensions=(()=>{
 const storage=base+':webSources',proxyKey=base+':relay';
 let saved=[],relay='';
 try{saved=JSON.parse(localStorage.getItem(storage)||'[]');relay=localStorage.getItem(proxyKey)||''}catch{}
 const check=(ok,msg)=>{if(!ok)throw Error(msg)};
 const kinds={manga:'MANGA',anime:'ANIME',movie:'MOVIE',series:'SERIES'};
 const label={search:'busca',chapters:'capítulos ou episódios',pages:'páginas ou vídeos'};
 function https(value,root){
  check(typeof value==='string'&&value.trim(),'Endereço ausente.');
  const u=new URL(value,root);
  check(u.protocol==='https:'&&!u.username&&!u.password,'Use apenas HTTPS sem credenciais.');
  return u.href;
 }
 function resolve(value,source,root=source.baseUrl){
  const url=https(value,root);
  check(new URL(url).origin===new URL(source.baseUrl).origin,'A fonte tentou consultar outro domínio.');
  return url;
 }
 function validate(source){
  check(source&&typeof source.name==='string'&&source.name.trim()&&source.name.length<=100,'Informe o nome da fonte.');
  check(Object.hasOwn(kinds,source.type),'Tipo esperado: manga, anime, movie ou series.');
  check(Number.isSafeInteger(source.version)&&source.version>=1,'A versão deve ser um inteiro positivo.');
  const baseUrl=https(source.baseUrl);
  check(!new URL(baseUrl).search&&!new URL(baseUrl).hash,'A URL base não pode ter parâmetros.');
  const id=source.id||source.name.trim().toLowerCase();
  check(typeof id==='string'&&id.trim()&&id.length<=160,'Identificador inválido.');
  const result={id,name:source.name.trim(),version:source.version,type:source.type,language:String(source.language||'').slice(0,24),baseUrl};
  for(const key of Object.keys(label)){
   const r=source[key];
   if(key==='chapters'&&source.type==='movie'&&!r)continue;
   check(r&&typeof r.selector==='string'&&r.selector.trim(),'Falta o seletor de '+label[key]+'.');
   const rule={};
   for(const field of ['format','selector','path','title','link','cover','description','year','url','linkTemplate','coverTemplate','fallbackUrl','externalTemplate','directVideo','filterField','filterValue']){
    if(!r[field])continue;
    check(typeof r[field]==='string'&&r[field].length<=600,'Regra inválida em '+label[key]+'.');
    rule[field]=r[field];
   }
   rule.format=rule.format||'html';
   check(['html','json'].includes(rule.format),'Formato esperado: html ou json.');
   if(key==='search'){
    check(rule.path?.includes('{query}'),'Falta search.path com {query}.');
    resolve(rule.path.replaceAll('{query}','amostra'),result);
    check(rule.title,'Preencha search.title.');
   }
   for(const field of ['linkTemplate','coverTemplate','externalTemplate'])if(rule[field]){
    check(rule.format==='json'&&/\{[a-zA-Z0-9_.-]+\}/.test(rule[field]),'Modelo JSON inválido.');
    const sample=rule[field].replace(/\{[a-zA-Z0-9_.-]+\}/g,'sample');
    if(field==='linkTemplate')resolve(sample,result);else https(sample,baseUrl);
   }
   if(rule.format==='html'){
    for(const field of ['selector','title','link','cover','description','year','url']){
     const q=rule[field]?.split('@')[0].trim();
     if(q&&q!=='.'){
      try{document.createDocumentFragment().querySelector(q)}
      catch{throw Error('Seletor CSS inválido em '+key+'.'+field)}
     }
    }
   }
   result[key]=rule;
  }
  return result;
 }
 const identity=r=>new URL(r.baseUrl).origin+'|'+r.id;
 function persist(list){localStorage.setItem(storage,JSON.stringify(list));saved=list}
 function install(source,origin='',pkg=''){
  const rule=validate(source),id=identity(rule),old=saved.find(x=>identity(x.rule)===id);
  if(old){
   check(old.rule.version<=rule.version,'Já existe uma versão mais recente.');
   if(!confirm('Substituir '+old.rule.name+' v'+old.rule.version+' por v'+rule.version+'?'))return false;
  }
  const entry={rule,origin,pkg,enabled:old?.enabled??true};
  persist([...saved.filter(x=>identity(x.rule)!==id),entry]);return true;
 }
 async function bounded(res,limit){
  check(res.ok,'A fonte respondeu com HTTP '+res.status+'.');
  check(Number(res.headers.get('content-length'))<=limit,'Resposta grande demais.');
  const reader=res.body.getReader(),chunks=[];let size=0;
  for(;;){
   const {done,value}=await reader.read();if(done)break;
   size+=value.length;if(size>limit){await reader.cancel();throw Error('Resposta grande demais.')}
   chunks.push(value);
  }
  return new Uint8Array(await new Blob(chunks).arrayBuffer());
 }
 async function download(url,limit=4*1024*1024){
  const opts={credentials:'omit',cache:'no-store',referrerPolicy:'no-referrer',redirect:'error',signal:AbortSignal.timeout(20000)};
  let response;
  try{response=await fetch(https(url),opts)}
  catch(e){
   if(!relay||!(e instanceof TypeError))throw e;
   const target=new URL(relay);target.searchParams.set('url',https(url));
   response=await fetch(target,opts);
  }
  return bounded(response,limit);
 }
 function extract(json,path){
  if(!path||path==='.')return json;
  return path.split('.').reduce((x,k)=>x!=null&&Object.hasOwn(x,k)?x[k]:undefined,json);
 }
 function parse(text,rule){
  if(rule.format==='json'){
   const list=extract(JSON.parse(text),rule.selector);
   check(Array.isArray(list),'O caminho JSON não aponta para uma lista.');
   return {list,field:(x,k)=>extract(x,k)};
  }
  // Keep untrusted markup inside an inert template. Never insert its elements into the UI.
  const template=document.createElement('template');template.innerHTML=text;
  const [css,attr]=rule.selector.split('@');
  const list=Array.from(template.content.querySelectorAll(css));
  function field(node,key){
   const [sub,a]=key.split('@');
   const child=!sub||sub==='.'?node:node.querySelector(sub);
   return (a?child?.getAttribute(a):child?.textContent)?.trim();
  }
  return {list,field,attr};
 }
 async function read(source,key,url){
  const rule=source[key],text=new TextDecoder().decode(await download(url));
  const {list,field,attr}=parse(text,rule),html=rule.format==='html';
  return list.slice(0,key==='search'?60:3000).map((x,n)=>{
   if(rule.filterField&&String(field(x,rule.filterField))!==rule.filterValue)return null;
   const render=pattern=>{
    let valid=true;
    const value=pattern.replace(/\{([a-zA-Z0-9_.-]+)\}/g,(_,k)=>{
     const v=field(x,k);
     if(!['string','number'].includes(typeof v)||!String(v).trim()||v==='.'||v==='..')valid=false;
     return encodeURIComponent(String(v));
    });
    return valid?value:'';
   };
   const get=(name,fallback)=>field(x,rule[name]||fallback);
   if(key==='pages'){
    const value=get('url',html?'@'+(attr||'src'):typeof x==='string'?'.':'url')||(rule.fallbackUrl&&field(x,rule.fallbackUrl));
    if(rule.directVideo==='true'&&!/\.(mp4|webm|m3u8)(?:[?#]|$)/i.test(value||''))return null;
    return value?https(value,url):null;
   }
   const link=rule.linkTemplate?render(rule.linkTemplate):get('link',html?'@href':'url')||(!rule.link&&html&&field(x,'a@href')),title=get('title',html?'.':'title');
   if(!link)return null;
   const ref=resolve(link,source,url);
   if(key==='chapters'){
    const external=rule.externalTemplate&&render(rule.externalTemplate);
    return {name:String(title||'Unidade '+(n+1)),id:ref,external:external?https(external,url):''};
   }
   if(!title)return null;
   const cover=rule.coverTemplate?render(rule.coverTemplate):rule.cover?get('cover'):null;
   let image='';if(cover){try{image=https(cover,url)}catch{}}
   const item=listing('tsu:'+identity(source)+'|'+ref,title,kinds[source.type],rule.year?get('year'):'',image,rule.description?get('description'):'');
   item.webSource=identity(source);item.webUrl=ref;
   return item;
  }).filter(Boolean);
 }
 function lookup(index,q){
  const entry=saved[index];check(entry?.enabled,'Fonte desativada.');
  const source=entry.rule;
  return read(source,'search',resolve(source.search.path.replaceAll('{query}',encodeURIComponent(q)),source));
 }
 function addOptions(select){
  saved.forEach(({rule,enabled},n)=>{
   if(enabled)select.add(new Option(rule.name+' · '+types[kinds[rule.type]],'tsu:'+n));
  });
 }
 function chapterSource(t){
  return saved.find(x=>x.enabled&&x.rule.chapters&&identity(x.rule)===t.webSource)?.rule;
 }
 async function chapterIds(t){
  const source=chapterSource(t);check(source,'Fonte ausente ou desativada.');
  const rows=await read(source,'chapters',resolve(t.webUrl,source));
  check(rows.length,'Nenhuma unidade encontrada.');
  return [...new Set(rows.map(u=>u.id))];
 }
 function attach(t){
  const action=document.createElement('button');action.className='primary';
  action.textContent=t.kind==='MANGA'?'Ler pela fonte':'Assistir pela fonte';
  $('#edit').before(action);
  action.onclick=async()=>{
   const entry=saved.find(x=>identity(x.rule)===t.webSource);
   if(!entry?.enabled)return manager('A fonte está ausente ou desativada. Instale ou ative a versão compatível.');
   const source=entry.rule;
   openDialog(head(t.title)+'<p class="muted" role="status">Carregando…</p><div id="unitsList"></div>');
   const info=panel.querySelector('p'),box=$('#unitsList');
   try{
    const ref=resolve(t.webUrl,source);
    const units=source.chapters?await read(source,'chapters',ref):[{name:t.title,id:ref}];
    check(units.length,'Nenhum capítulo ou episódio foi encontrado. Confira as regras.');
    info.textContent=source.name;
    const select=document.createElement('select');select.setAttribute('aria-label','Capítulo ou episódio');
    units.forEach((u,i)=>select.add(new Option(u.name,i,false,t.onlineUnit===u.id)));
    const go=document.createElement('button');go.textContent='Abrir';go.className='primary';
    const options=document.createElement('div');box.append(select,go,options);
    select.onchange=()=>options.replaceChildren();
    go.onclick=async()=>{
     const u=units[+select.value];go.disabled=select.disabled=true;options.replaceChildren();info.textContent='Carregando…';
     try{
      const links=await read(source,'pages',u.id);
      if(!box.isConnected||!panel.open)return;
      if(!links.length){
      info.textContent='Sem mídia direta. Você pode abrir a unidade na fonte.';
      const a=document.createElement('a');a.href=u.external||resolve(u.id,source);a.target='_blank';a.rel='noopener noreferrer';a.className='secondary';a.textContent='Abrir página da fonte';options.append(a);return;
     }
      const state={progress:{unitId:t.onlineUnit,position:t.position,percent:t.percent}};
      const manga=t.kind==='MANGA';
      function report(unit,pos,duration){
       t.onlineUnit=unit.id;
       record(t,pos,Math.floor((pos+(manga?1:0))*100/duration),unit.name+(manga?' · Pág. '+(pos+1):''));
      }
      if(manga)return readPages(state,u,links,report);
      info.textContent='Escolha o vídeo';
      links.forEach((link,i)=>{
       const b=document.createElement('button');b.textContent='Vídeo '+(i+1)+' · '+new URL(link).hostname;
       b.className='secondary';b.onclick=()=>playVideo(state,u,link,report);options.append(b);
      });
     }catch(e){info.textContent=directError(e)}finally{go.disabled=select.disabled=false}
    };
   }catch(e){info.textContent=directError(e)}
  };
 }
 async function inspect(bytes){
  if(location.protocol==='file:')return TsumugiConverter.inspect(bytes);
  const worker=new Worker('./converter.js');
  let timer;
  try{return await new Promise((ok,fail)=>{
   timer=setTimeout(()=>fail(Error('O pacote excedeu o tempo de análise.')),12000);
   worker.onmessage=e=>e.data.error?fail(Error(e.data.error)):ok(e.data);
   worker.onerror=()=>fail(Error('Falha ao abrir o analisador.'));
   worker.postMessage(bytes.buffer,[bytes.buffer]);
  })}finally{clearTimeout(timer);worker.terminate()}
 }
 const decode=bytes=>JSON.parse(new TextDecoder().decode(bytes).replace(/^\uFEFF/,''));
 function catalog(json,origin){
  const entries=Array.isArray(json)?json:json.sources||json.extensions||[json];
  check(Array.isArray(entries)&&entries.length&&entries.length<=12000,'Índice vazio ou formato incompatível.');
  return entries.map(x=>{
   if(!x||typeof x!=='object')return null;
   const name=String(x.name||x.pkg||x.id||'Sem nome');
   if(x.search)return {name,rule:x};
   const path=x.web||x.manifest||x.apk||x.jar||x.url;
   if(typeof path!=='string')return null;
   try{
    const url=https(x.apk===path&&!path.includes('/')?'apk/'+path:path,origin||undefined);
    return {name,url,version:x.version||x.versionCode||'',lang:x.lang||''};
   }catch{return null}
  }).filter(Boolean);
 }
 function control(text,fn,style='secondary'){
  const b=document.createElement('button');b.type='button';b.textContent=text;b.className=style;b.onclick=fn;return b;
 }
 function text(el,value,cls='muted'){
  const p=document.createElement('p');p.className=cls;p.textContent=value;el.append(p);return p;
 }
 function exportRule(rule){
  const a=document.createElement('a');
  a.download=rule.name.replace(/[^\p{L}\d_-]/gu,'_')+'.tsumugi.json';
  a.href=URL.createObjectURL(new Blob([JSON.stringify(rule,null,2)],{type:'application/json'}));
  a.click();setTimeout(()=>URL.revokeObjectURL(a.href),3000);
 }
 function review(raw,origin,pkg,back){
  openDialog(head('Revisar fonte')+'<p class="muted">Confira o domínio e as regras. O navegador consultará essa origem e carregará as imagens e vídeos fornecidos por ela. A regra é armazenada internamente, sem instalar aplicativos Android.</p><textarea id="rules" spellcheck="false" rows="13" aria-label="Regras JSON"></textarea><p role="status" class="muted"></p><div id="reviewActions"></div>','extensionDialog');
  const edit=$('#rules'),status=panel.querySelector('[role=status]');
  edit.value=JSON.stringify(raw,null,2);
  function verify(){
   try{
    const rule=validate(JSON.parse(edit.value));
    status.textContent='Estrutura válida · '+new URL(rule.baseUrl).hostname+' · v'+rule.version;
    return rule;
   }catch(e){status.textContent='Rascunho · '+e.message}
  }
  edit.oninput=verify;verify();
  $('#reviewActions').append(control('Ativar fonte',()=>{
   try{
    const valid=verify();if(valid&&install(valid,origin,pkg))manager('Fonte ativada. Selecione o catálogo na busca.');
   }catch(e){status.textContent=e.message}
  },'primary'),control('Exportar JSON',()=>{const rule=verify();if(rule)exportRule(rule)}),control('Voltar',back));
 }
 function showBackup(entries){
  openDialog(head('Fontes do backup')+'<p class="muted">Somente fontes configuradas serão consultadas. Seu acervo, histórico e preferências não serão importados nem enviados.</p><div id="backupSources"></div>','extensionDialog');
  const box=$('#backupSources');
  for(const item of entries){
   const section=document.createElement('section');box.append(section);text(section,item.name,'');
   const info=text(section,item.kind==='repo'?Object.keys(item.selected).length+' pacotes selecionados':item.kind==='stremio'?'Manifesto Stremio':item.kind==='jar'?'Pacote JAR':'Formato ainda não suportado');
   if(item.kind==='unsupported')continue;
   if(item.kind==='repo'&&nativeSources.available)nativeSources.backupControls(section,item);
   const b=control(item.kind==='stremio'?'Verificar e adicionar':item.kind==='repo'?'Localizar pacotes':'Analisar JAR',async()=>{
    b.disabled=true;info.textContent='Consultando.';
    try{
     if(item.kind==='stremio'){
      const manifest=await readManifest(item.url);
      if(!section.isConnected||!panel.open)return;
      saveManifest(manifest);info.textContent='Manifesto adicionado. A reprodução depende da mídia oferecida.';
      return;
     }
     if(item.kind==='jar'){
      const bytes=await download(item.url,24*1024*1024);
      if(section.isConnected&&panel.open)await importBytes(bytes,item.url,'',()=>showBackup(entries));
      return;
     }
     const index=await TsumugiRepos.index(item.url,download),matches=TsumugiRepos.match(item,index);
     if(!section.isConnected||!panel.open)return;
     const list=document.createElement('div');section.append(list);
     info.textContent=matches.filter(x=>x.entry).length+' de '+matches.length+' pacotes encontrados.';
     if(!matches.length)text(list,'Nenhuma fonte ativa neste repositório no backup.');
     for(const m of matches){
      if(!m.entry){text(list,m.pkg+' · '+(m.ambiguous?'resultado ambíguo':'não encontrado'));continue}
      const e=m.entry,status=text(list,e.name+(e.version?' · v'+e.version:'')+(m.languages.filter(Boolean).length?' · '+m.languages.filter(Boolean).join(', '):''));
      const test=control('Analisar '+e.name,async()=>{
       test.disabled=true;status.textContent='Analisando '+e.name;
       try{
        const data=await download(e.url,24*1024*1024);
        if(list.isConnected&&panel.open)await importBytes(data,item.url,e.url,()=>showBackup(entries));
       }catch(err){status.textContent=directError(err)}finally{test.disabled=false}
      });list.append(test);
     }
     b.remove();
    }catch(err){info.textContent=directError(err)}finally{b.disabled=false}
   });section.append(b);
  }
  box.append(control('Voltar às fontes',()=>manager()));
 }
 async function importBytes(bytes,origin='',pkg='',returnTo=null){
  check(bytes.length>0&&bytes.length<=24*1024*1024,'Tamanho inválido. O limite é 24 MB.');
  if(bytes[0]===80&&bytes[1]===75){
   const result=await inspect(bytes);
   if(!panel.open)return;
   const show=()=>{
    openDialog(head('Análise do pacote')+'<div id="report"></div>','extensionDialog');
    const report=$('#report');
    text(report,result.scanned+' arquivos de código analisados · '+result.found.length+' regras ou rascunhos. Nenhum código do pacote foi executado.');
    result.notes.forEach(note=>text(report,note));
    result.found.forEach((rule,i)=>{
     let message='Convertida';try{validate(rule)}catch(e){message='Incompleta · '+e.message}
     report.append(control((rule?.name||'Classe '+(i+1))+' · '+message,()=>review(rule,origin,pkg,show)));
    });
    report.append(control(returnTo?'Voltar ao backup':'Voltar às fontes',returnTo||(()=>manager())));
   };
   show();return;
  }
  let entries;
  if(origin&&/\.pb(?:\.gz)?$/i.test(new URL(origin).pathname)&&!pkg){
   const raw=await TsumugiRepos.index(origin,(url,limit)=>url===origin?bytes:download(url,limit));
   entries=catalog(raw,origin);
  }else{
   check(bytes.length<=4*1024*1024,'JSON acima de 4 MB.');
   const json=decode(bytes),backup=TsumugiRepos.backup(json);
   if(backup)return showBackup(backup);
   entries=catalog(json,origin);
  }
  check(entries.length,'O índice não oferece fontes compatíveis. Use JSON, APK ou JAR. Links relativos exigem um índice por URL.');
  if(entries.length===1&&entries[0].rule)return review(entries[0].rule,origin,pkg,()=>manager());
  check(!pkg,'O arquivo selecionado contém outro índice em vez de uma fonte.');
  const show=()=>{
   openDialog(head('Repositório')+'<label>Filtrar fontes<input type="search" id="findSource" placeholder="Nome ou idioma"></label><p class="muted" role="status"></p><div id="entries"></div>','extensionDialog');
   const box=$('#entries'),status=panel.querySelector('[role=status]');
   function draw(){
    const q=$('#findSource').value.toLowerCase(),found=entries.filter(x=>(x.name+' '+(x.lang||'')).toLowerCase().includes(q));
    box.replaceChildren();status.textContent=found.length+' fontes · exibindo até 80. Refine o filtro para localizar outras.';
    for(const x of found.slice(0,80)){
     const b=control([x.name,x.lang,x.version,x.url?new URL(x.url).hostname:'JSON'].filter(Boolean).join(' · '),async()=>{
      if(x.rule)return review(x.rule,origin,'',show);
      try{
       b.disabled=true;status.textContent='Analisando '+x.name+'…';
       const data=await download(x.url,24*1024*1024);
       if(box.isConnected&&panel.open)await importBytes(data,origin,x.url);
      }catch(e){status.textContent=directError(e)}finally{b.disabled=false}
     });
     box.append(b);
    }
   }
   $('#findSource').oninput=draw;draw();panel.append(control('Voltar às fontes',()=>manager()));
  };
  show();
 }
 function manager(message=''){
  openDialog(head('Extensões web')+'<p class="muted">Importe um backup do Tsumugi, um repositório JSON ou Protobuf, ou analise uma extensão. APK e JAR só são convertidos quando contêm regras reconhecíveis.</p><form><label>Endereço HTTPS<input required name="address" type="url" placeholder="https://example.org/index.min.json"></label><button class="primary">Abrir endereço</button></form><input id="archive" type="file" hidden accept=".json,.apk,.jar"><button class="secondary" id="choose">Escolher JSON, APK ou JAR</button><p role="status" class="muted"></p><div id="webInstalled"></div><details><summary>Proxy opcional para CORS</summary><p class="muted">Se o acesso direto falhar, o proxy receberá os endereços consultados, incluindo buscas. Use apenas um Worker seu. Deixe vazio para desativar.</p><label>URL do Worker<input type="url" id="relay" placeholder="https://relay.example.workers.dev/"></label><button class="secondary" id="saveRelay">Salvar preferência</button></details><button class="secondary" id="return">Voltar à busca</button>','extensionDialog');
  const form=panel.querySelector('form'),status=panel.querySelector('[role=status]'),input=$('#archive'),box=$('#webInstalled');
  status.textContent=message;
  $('#return').onclick=directSearch;
  if(nativeSources.available)box.append(control('Gerenciar fontes nativas',()=>nativeSources.manager()));
  $('#relay').value=relay;
  $('#saveRelay').onclick=()=>{
   try{
    const value=$('#relay').value.trim(),next=value?https(value):'';
    localStorage.setItem(proxyKey,next);relay=next;manager(next?'Proxy configurado.':'Proxy desativado.');
   }catch(e){status.textContent=e.message}
  };
  async function load(url,file){
   try{
    status.textContent='Verificando…';
    if(file)check(file.size<=24*1024*1024,'O limite é 24 MB.');
    const bytes=file?new Uint8Array(await file.arrayBuffer()):await download(url,24*1024*1024);
    if(panel.open&&form.isConnected)await importBytes(bytes,url);
   }catch(e){status.textContent=directError(e)}
  }
  form.onsubmit=e=>{e.preventDefault();return load(form.elements.address.value.trim())};
  $('#choose').onclick=()=>input.click();
  input.onchange=()=>{const f=input.files[0];input.value='';if(f)return load('',f)};
  const urls=new Set(saved.map(x=>x.origin).filter(Boolean));
  for(const url of urls)box.append(control('Atualizar · '+new URL(url).hostname,()=>load(url)));
  for(const entry of saved){
   const r=entry.rule,section=document.createElement('section');box.append(section);
   text(section,r.name+' · v'+r.version,'');
   text(section,new URL(r.baseUrl).hostname+' · '+types[r.type.toUpperCase()]+' · '+(entry.enabled?'Ativa':'Desativada'));
   const row=document.createElement('div');row.className='row';
   row.append(control(entry.enabled?'Desativar':'Ativar',()=>{persist(saved.map(x=>x===entry?{...x,enabled:!x.enabled}:x));manager()},''),
    control('Ver JSON',()=>review(r,entry.origin,entry.pkg,()=>manager()),''),
    control('Remover',()=>{if(confirm('Remover a fonte? Os títulos serão mantidos.')){persist(saved.filter(x=>x!==entry));manager()}},''));
   section.append(row);
  }
 }
 return {chapterSource,chapterIds,lookup,attach,addOptions,manager,validate,importBytes,fetchPublic:download,entries:()=>saved.slice(),replace:persist};
})();
