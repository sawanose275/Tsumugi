'use strict';
// Browser-only adapters. Never send the library to a catalog.
const providersKey=base+':manifests';
let providers=[];
try{providers=JSON.parse(localStorage.getItem(providersKey)||'[]').filter(p=>safeURL(p.root))}catch{}
async function directJSON(url,opts={}){
 const r=await fetch(url,{...opts,credentials:'omit',cache:'no-store',referrerPolicy:'no-referrer',signal:opts.signal||AbortSignal.timeout(17000)});
 if(!r.ok)throw Error(r.status===429?'Limite de consultas atingido. Tente novamente mais tarde.':'A fonte respondeu com erro '+r.status+'.');
 const json=await r.json();
 if(json.errors?.length)throw Error('A fonte não conseguiu processar a pesquisa.');
 return json;
}
function directError(e){
 return e instanceof TypeError?'A fonte não respondeu ou bloqueou o acesso do navegador (CORS). Tente outra fonte.':
 e.name==='TimeoutError'?'A fonte demorou para responder.':e.message;
}
function listing(id,title,kind,year,cover,description,backdrop){
 return {id:String(id),title:String(title||'Sem título').slice(0,180),kind,year:String(year||'').slice(0,4),
 cover:safeURL(cover),backdrop:safeURL(backdrop),description:String(description||'').replace(/<[^>]+>/g,' ').slice(0,4000),
 status:'PLAN',percent:0,updated:0};
}
async function lookup(key,q){
 const [service,type]=key.split(':');
 if(service==='native')return nativeSources.lookup(type,q);
 if(service==='tsu')return extensions.lookup(+type,q);
 const provider=service==='addon'?providers[+type]:null;
 const catalog=provider?.catalogs[+key.split(':')[2]];
 if(!catalog||provider.enabled===false)throw Error('Adicione ou selecione uma fonte.');
 const root=provider.root;
 const result=await directJSON(root+'/catalog/'+encodeURIComponent(catalog.type)+'/'+encodeURIComponent(catalog.id)+(catalog.search?'/search='+encodeURIComponent(q):'')+'.json');
 return result.metas.filter(m=>m.id&&m.name&&(catalog.search||m.name.toLowerCase().includes(q.toLowerCase()))).slice(0,40).map(m=>{
  const kind=({movie:'MOVIE',series:'SERIES',anime:'ANIME'})[m.type||catalog.type]||'MOVIE';
  return listing(m.id,m.name,kind,m.releaseInfo||m.year,m.poster,m.description,m.background);
 });
}
async function readManifest(address){
 const url=new URL(address);
 if(url.protocol!=='https:'||url.username||url.password||url.search||url.hash||!url.pathname.endsWith('/manifest.json'))throw Error('Use uma URL HTTPS terminada em /manifest.json.');
 const root=url.href.slice(0,-14),manifest=await directJSON(url.href);
 const catalogs=(manifest.catalogs||[]).filter(c=>c.id&&['movie','series','anime'].includes(c.type)).map(c=>({
  name:String(c.name||c.id),id:String(c.id),type:c.type,search:c.extra?.some(x=>x.name==='search')||c.extraSupported?.includes('search')||false
 }));
 const stream=manifest.resources?.some(r=>(r.name||r)==='stream')||false;
 if(!catalogs.length&&!stream)throw Error('O manifesto não oferece catálogos de vídeo ou streams compatíveis.');
 return {root,name:String(manifest.name||url.hostname),catalogs,stream,meta:manifest.resources?.some(r=>(r.name||r)==='meta')||false};
}
function replaceProviders(next){
 localStorage.setItem(providersKey,JSON.stringify(next));providers=next;
}
function saveManifest(manifest){
 const next=[...providers.filter(p=>p.root!==manifest.root),manifest];
 localStorage.setItem(providersKey,JSON.stringify(next));providers=next;
}
function sourceManager(){
 openDialog(head('Fontes do navegador')+'<p class="muted">Adicione um manifesto Stremio HTTPS de confiança. A URL fica neste navegador e pode conter dados privados. O provedor precisa permitir acesso direto por CORS.</p><div id="installed"></div><form><label>URL do manifesto<input type="url" required name="url" placeholder="https://…/manifest.json"></label><p class="muted" role="alert"></p><button class="primary">Adicionar fonte</button></form><button id="returnSearch" class="secondary">Voltar à busca</button>');
 providers.forEach((p,i)=>{
  const row=document.createElement('p');row.className='row';
  row.textContent=p.name;
  const remove=document.createElement('button');remove.textContent='Remover';
  remove.onclick=()=>{const next=providers.filter((_,n)=>n!==i);localStorage.setItem(providersKey,JSON.stringify(next));providers=next;sourceManager()};
  row.append(remove);$('#installed').append(row);
 });
 $('#returnSearch').onclick=directSearch;
 const form=panel.querySelector('form');
 form.onsubmit=async e=>{
  e.preventDefault();
  const status=form.querySelector('p'),button=form.querySelector('button');
  button.disabled=true;status.textContent='Verificando manifesto…';
  try{
   const manifest=await readManifest(form.elements.url.value.trim());
   if(!form.isConnected||!panel.open)return;
   saveManifest(manifest);sourceManager();
  }catch(err){status.textContent=directError(err);button.disabled=false}
 };
}
function directSearch(){
 openDialog(head('Buscar nas fontes')+'<form><label>Catálogo<select name="catalog"></select></label><label>Título<input type="search" name="term" maxlength="160" autofocus required></label><button class="primary">Buscar</button><p role="status" class="muted"></p></form><div id="matches"></div><button class="secondary" id="manage">Gerenciar fontes Stremio</button>');
 $('#manage').onclick=sourceManager;
 $('#manage').insertAdjacentHTML('beforebegin','<button class="secondary" id="manageWeb">Extensões web · JSON, APK e JAR</button>');
 $('#manageWeb').onclick=()=>extensions.manager();
 const form=panel.querySelector('form'),select=form.elements.catalog,results=$('#matches'),status=form.querySelector('p');
 form.elements.term.value=query.value;
 providers.forEach((p,i)=>p.enabled!==false&&p.catalogs.forEach((c,j)=>select.add(new Option(p.name+' · '+c.name,'addon:'+i+':'+j))));
 nativeSources.addOptions(select);
 extensions.addOptions(select);
 if(!select.options.length){
  form.hidden=true;
  results.textContent='Adicione uma extensão web ou um manifesto com catálogo para começar a buscar.';
 }
 select.onchange=()=>{results.replaceChildren();status.textContent=''};
 form.onsubmit=async e=>{
  e.preventDefault();const q=form.elements.term.value.trim();if(!q)return;
  const button=form.querySelector('button');button.disabled=select.disabled=true;results.replaceChildren();status.textContent='Buscando…';
  try{
   const rows=await lookup(select.value,q);
   status.textContent=rows.length?'Escolha um título para adicionar à biblioteca local.':'Nenhum resultado nesta fonte.';
   for(const item of rows){
    const b=document.createElement('button');b.className='result';
    b.innerHTML=poster(item)+'<span>'+esc(item.title)+'<small>'+esc(item.year)+' · '+types[item.kind]+'</small></span>'+icon('plus');
    if(items.some(x=>x.id===item.id)){b.disabled=true;b.lastElementChild.remove();b.querySelector('small').textContent='Na biblioteca'}
    b.onclick=()=>{
     try{
      if(!items.some(x=>x.id===item.id))save([{...item,added:Date.now()},...items]);
      query.value='';filter='ALL';slide=0;panel.close();location.hash='biblioteca';navigate();notify('Título adicionado');
     }catch{status.textContent='Não foi possível salvar. Confira o espaço no navegador.'}
    };
    results.append(b);
   }
  }catch(err){status.textContent=directError(err)}finally{button.disabled=select.disabled=false}
 };
}
async function seriesEpisodes(id){
 const candidates=providers.filter(p=>p.enabled!==false&&(p.meta||p.meta===undefined&&p.catalogs.some(c=>c.type==='series')));
 for(const p of candidates){
  try{
   const data=await directJSON(p.root+'/meta/series/'+encodeURIComponent(id)+'.json');
   if(Array.isArray(data.meta?.videos)&&data.meta.videos.length)return data.meta.videos;
  }catch{}
 }
 if(/^tt\d+$/.test(id)){
  const data=await directJSON('https://v3-cinemeta.strem.io/meta/series/'+id+'.json');
  if(data.meta?.videos?.length)return data.meta.videos;
 }
 throw Error('Adicione um manifesto com metadados de séries ou atualize o manifesto instalado para listar episódios.');
}
function attachOnline(t){
 const button=document.createElement('button');button.className='primary';button.textContent='Assistir por fonte';
 $('#edit').before(button);
 button.onclick=async()=>{
  const sources=providers.filter(p=>p.enabled!==false&&p.stream);
  if(!sources.length)return sourceManager();
  const series=t.kind!=='MOVIE',kind=series?'series':'movie';
  openDialog(head(t.title)+'<form><label>Fonte<select name="provider"></select></label><label>Episódio ou filme<select name="episode"></select></label><button disabled class="primary">Consultar vídeos</button></form><p role="status" class="muted"></p><div id="links"></div>');
  const form=panel.querySelector('form'),info=panel.querySelector('p'),links=$('#links');
  sources.forEach((p,i)=>form.elements.provider.add(new Option(p.name,i)));
  try{
   info.textContent='Carregando…';
   const units=series?(await seriesEpisodes(t.id)).map(v=>({id:v.id,name:'T'+v.season+' · E'+v.episode+' — '+(v.title||v.name||'')})):[{id:t.id,name:t.title}];
   if(!units.length)throw Error('Nenhum episódio disponível.');
   units.forEach((u,i)=>form.elements.episode.add(new Option(u.name,i,false,u.id===t.onlineUnit)));
   info.textContent='';form.querySelector('button').disabled=false;
   form.onchange=()=>links.replaceChildren();
   form.onsubmit=async e=>{
    e.preventDefault();const unit=units[+form.elements.episode.value];
    const provider=sources[+form.elements.provider.value];
    links.replaceChildren();info.textContent='Consultando…';
    const controls=Array.from(form.elements);controls.forEach(c=>c.disabled=true);
    try{
     const reply=await directJSON(provider.root+'/stream/'+kind+'/'+encodeURIComponent(unit.id)+'.json');
     for(const s of reply.streams||[]){
      if(!safeURL(s.url)||s.headers||s.behaviorHints?.proxyHeaders||s.behaviorHints?.headers||/\.torrent($|\?)/i.test(s.url))continue;
      const b=document.createElement('button');b.className='secondary';b.textContent=[s.name,s.title||s.description].filter(Boolean).join(' · ')||'Reproduzir';
      b.onclick=()=>playVideo({progress:{unitId:t.onlineUnit,percent:t.percent,position:t.position}},unit,s.url,(u,pos,duration)=>{
       t.onlineUnit=u.id;record(t,pos,Math.floor(pos*100/duration),u.name);
      });
      links.append(b);
     }
     info.textContent=links.childElementCount?'':'Nenhum link HTTPS compatível com o navegador.';
    }catch(err){info.textContent=directError(err)}finally{controls.forEach(c=>c.disabled=false)}
   };
  }catch(err){info.textContent=directError(err)}
 };
}
$('#sources').onclick=directSearch;
query.addEventListener('keydown',e=>{if(e.key==='Enter'){if(page==='explorar')explore.render();else directSearch()}});
