'use strict';
const $ = s => document.querySelector(s);
const paths = {
 home:'M3 10 12 3l9 7v11h-6v-7H9v7H3z',books:'M4 4v16M9 4v16m5-15 6 14',
 clock:'M21 12a9 9 0 1 1-9-9 9 9 0 0 1 9 9M12 7v5l3 2',
 search:'M17 10a7 7 0 1 1-14 0 7 7 0 0 1 14 0m-2 5 6 6',
 plus:'M12 4v16M4 12h16',close:'M5 5l14 14M19 5 5 19',left:'m15 6-6 6 6 6',right:'m9 6 6 6-6 6',
 settings:'M10 2h4l.7 2.5 2 .9 2.4-1.1 2 3.5-1.8 2 .2 2.2 1.9 1.7-1.8 3.7-2.5-.6-1.8 1.3-.5 2.9H10l-.8-2.6-2-1-2.5.8-2-3.6 1.9-2-.1-2.1-1.9-1.8 2-3.7 2.6.7 2-1zM15.4 12a3.4 3.4 0 1 1-6.8 0 3.4 3.4 0 0 1 6.8 0',
 sort:'M4 5h15M4 11h10M4 17h6m9-7v10m-3-3 3 3 3-3',upload:'M12 16V3m-5 5 5-5 5 5M4 15v5h16v-5',
 info:'M21 12a9 9 0 1 1-9-9 9 9 0 0 1 9 9M12 11v5m0-9v.5',
 read:'M12 6Q7 3 2 5v14q5-2 10 1 5-3 10-1V5q-5-2-10 1v14',play:'M6 4v16l13-8Z'
};
const icon = k => '<svg aria-hidden="true" viewBox="0 0 24 24" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" stroke-linecap="round" fill="none"><path d="'+paths[k]+'"/></svg>';
document.querySelectorAll('[data-icon]').forEach(el=>el.insertAdjacentHTML('afterbegin',icon(el.dataset.icon)));
const esc = x=>String(x??'').replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;');
const safeURL = x=>typeof x==='string' && /^https:\/\//i.test(x)?x:'';
const types={MOVIE:'Filme',SERIES:'Série',ANIME:'Anime',MANGA:'Mangá'};
const states={PLAN:'Planejado',IN_PROGRESS:'Em andamento',PAUSED:'Pausado',COMPLETED:'Concluído'};
const names=['Todos','Filmes','Séries','Animes','Mangás'];
const stories=[
 'Ao nascer do sol, Lia encontrou uma carta dentro da velha caixa de correio. O envelope tinha o selo de uma vila que desaparecera dos mapas havia cem anos.',
 'A carta trazia uma só instrução. “Siga o vento até ouvir o sino.” Lia prendeu o cachecol vermelho e tomou a trilha que subia por entre os pinheiros.',
 'Quando o vale se abriu diante dela, um som de bronze atravessou a neblina. No fundo da carta, antes em branco, começou a surgir um mapa.',
 'Lia reconheceu a curva do rio, a ponte de madeira e o jardim da avó. O mapa não apontava para um lugar perdido. Mostrava o caminho de volta para casa.'
];
const demo=[
 ['Além do Vale','MANGA',2025,'Uma jovem viajante segue uma trilha esquecida entre montanhas e descobre os segredos de um vale perdido.'],
 ['Sol de Cinzas','ANIME',2024,'Um andarilho retorna à cidade onde o sol nunca se põe.'],
 ['Oceano Profundo','MOVIE',2023,'Um mergulho em busca do último canto de uma baleia.'],
 ['Flores de Tinta','MANGA',2025,'As flores de um velho caderno começam a crescer fora das páginas.'],
 ['Estação Verão','SERIES',2024,'O último bonde do bairro reúne antigos amigos.'],
 ['Órbita Vermelha','MOVIE',2026,'Sozinha em um mundo de areia, uma astronauta recebe um sinal inesperado.']
].map(([title,kind,year,description],art)=>({id:'demo'+art,title,kind,year,description,art,status:'PLAN',percent:0,updated:0}));
const panel=$('#panel'), query=$('#query');
const base='tsumugi-web-v1:'+location.pathname.replace(/index\.html$/,'');
let items=[], sample={}, filter='ALL', slide=0, page, shown=[], timer, urls=[], db;
try{
 items=JSON.parse(localStorage.getItem(base)||'[]');
 sample=JSON.parse(localStorage.getItem(base+':example')||'{}');
 Object.assign(demo[0],sample);
}catch{ alert('Não foi possível abrir os dados locais. Verifique as permissões do navegador.'); }
function notify(text){
 const el=$('#toast'); el.textContent=text;el.hidden=false;
 clearTimeout(timer);timer=setTimeout(()=>el.hidden=true,3600);
}
function save(list){
 localStorage.setItem(base,JSON.stringify(list));
 items=list;
}
function update(item,changes){
 Object.assign(item,changes,{updated:Date.now()});
 if(item.art===0) localStorage.setItem(base+':example',JSON.stringify(item));
 else save(items);
}
function filesDB(){
 return db??=new Promise((resolve,reject)=>{
  const req=indexedDB.open(base,1);
  req.onupgradeneeded=()=>req.result.createObjectStore('media');
  req.onsuccess=()=>resolve(req.result);
  req.onerror=()=>reject(req.error);
 });
}
async function media(id,files){
 const database=await filesDB();
 return new Promise((resolve,reject)=>{
  const tx=database.transaction('media',files===undefined?'readonly':'readwrite');
  const store=tx.objectStore('media');
  const req=files===undefined?store.get(id):files===null?store.delete(id):store.put(files,id);
  tx.oncomplete=()=>resolve(req.result);
  tx.onabort=()=>reject(tx.error);
 });
}
function openDialog(content,cls=''){
 panel.className=cls;
 panel.innerHTML=content;
 if(!panel.open)panel.showModal();
 panel.scrollTop=0;
}
function head(title){
 return '<div class="row"><h2>'+esc(title)+'</h2><button type="button" class="circle" aria-label="Fechar" data-close>'+icon('close')+'</button></div>';
}
panel.onclick=e=>{if(e.target.closest('[data-close]'))panel.close()};
panel.onclose=()=>{
 if(panel.open)return;
 panel.replaceChildren();urls.forEach(u=>URL.revokeObjectURL(u));urls=[];render();
};
function poster(t){
 const art=t.art??(t.title.length%6);
 return '<span class="poster '+(t.art==null?'placeholder':'art')+'" style="background-position:'+art%3*50+'% '+Math.floor(art/3)*100+'%">'+
 (t.art==null?'<span class="coverTitle">'+esc(t.title)+'</span>':'')+
 (t.cover?'<img loading="lazy" alt="" src="'+esc(safeURL(t.cover))+'">':'')+
 '<small>'+icon(t.kind==='MANGA'?'read':'play')+types[t.kind]+'</small>'+
 (t.percent?'<span class="track"><b style="width:'+t.percent+'%"></b></span>':'')+'</span>';
}
document.addEventListener('error',e=>{if(e.target.matches?.('.poster img'))e.target.remove()},true);
let remoteItems=null;
const data=()=>remoteItems??(items.length?items:demo);
function hero(){
 const el=$('#hero');el.replaceChildren();
 if(page!=='inicio'||query.value||!data().length)return;
 const list=data().slice().sort((a,b)=>b.updated-a.updated).slice(0,5);
 slide=(slide+list.length)%list.length;
 const t=list[slide], readable=!t.ticket&&(t.art===0||t.fileCount);
 el.innerHTML='<div class="scene"></div><div><div class="eyebrow">'+(t.art!=null?'Coleção de exemplo':'Na sua biblioteca')+'</div><h1>'+esc(t.title)+'</h1>'+
 '<div class="row meta">'+[types[t.kind],t.year,t.art===0?'4 páginas':states[t.status],t.percent?t.percent+'%':''].filter(Boolean).map(esc).join('<i></i>')+'</div>'+
 '<p class="blurb">'+esc(t.description)+'</p><div class="row"><button class="primary" id="go">'+
 (readable?icon(t.kind==='MANGA'?'read':'play')+(t.kind==='MANGA'?(t.percent&&t.percent<100?'Continuar lendo':'Ler agora'):(t.percent&&t.percent<100?'Continuar':'Assistir')):icon('info')+'Ver detalhes')+'</button>'+
 (readable?'<button class="circle" id="info" aria-label="Ver detalhes">'+icon('info')+'</button>':'')+'</div></div>'+
 (list.length>1?'<div class="row dots">'+list.map((_,i)=>'<button data-slide="'+i+'" aria-label="Destaque '+(i+1)+'" class="'+(slide===i?'active':'')+'"></button>').join('')+'</div><div class="row arrows"><button data-slide="'+(slide-1)+'" aria-label="Anterior">'+icon('left')+'</button><button data-slide="'+(slide+1)+'" aria-label="Próximo">'+icon('right')+'</button></div>':'');
 const bg=safeURL(t.backdrop)||safeURL(t.cover);
 const scene=el.querySelector('.scene');
 if(bg)scene.style.backgroundImage='url('+JSON.stringify(bg)+'),url(vale.jpg)';
 else if(t.art>0){
  scene.style.backgroundImage='url(capas.jpg)';scene.style.backgroundSize='300% auto';
  scene.style.backgroundPosition=t.art%3*50+'% '+(t.art<3?'18%':'82%');
 }else scene.style.backgroundImage='url(vale.jpg)';
 $('#go').onclick=()=>readable?view(t):details(t);
 if($('#info'))$('#info').onclick=()=>details(t);
 el.querySelectorAll('[data-slide]').forEach(b=>b.onclick=()=>{slide=+b.dataset.slide;hero()});
}
function render(){
 $('#sources').hidden=remoteItems!==null;
 hero();
 const q=query.value.trim().toLocaleLowerCase();
 shown=data().filter(t=>(page!=='historico'||t.updated)&&(filter==='ALL'||t.kind===filter)&&t.title.toLocaleLowerCase().includes(q));
 const key=$('#order').value;
 shown.sort((a,b)=>key==='title'?a.title.localeCompare(b.title,'pt-BR'):key==='recent'?(b.updated||b.added||0)-(a.updated||a.added||0):Number(b[key]||0)-Number(a[key]||0));
 $('#title').textContent=q?'Resultados':page==='historico'?'Histórico':'Minha biblioteca';
 $('#count').textContent=shown.length;
 $('#filters').innerHTML=['ALL',...Object.keys(types)].map((key,i)=>'<button data-key="'+key+'" aria-pressed="'+(key===filter)+'" class="'+(key===filter?'on':'')+'">'+names[i]+'</button>').join('');
 $('#cards').innerHTML=shown.map((t,i)=>'<button class="card" data-card="'+i+'">'+poster(t)+'<strong>'+esc(t.title)+'</strong><em>'+esc(page==='historico'?new Date(t.updated).toLocaleDateString('pt-BR'):(t.year||types[t.kind]))+' · '+esc(t.unit||states[t.status])+'</em></button>').join('')||
 '<div class="empty">'+(page==='historico'&&!q?'Seu histórico aparecerá aqui quando você ler ou assistir a um título.':'Nenhum título encontrado.')+'<button class="secondary" id="reset">Ver biblioteca</button></div>';
 $('#note').textContent=remoteItems?'Biblioteca do servidor':items.length?'Acervo salvo neste navegador':'Os exemplos saem de cena quando você adiciona seu primeiro título.';
}
function navigate(){
 page=location.hash.slice(1)||'inicio';filter='ALL';query.value='';slide=0;
 document.querySelectorAll('nav a').forEach(a=>a.hash==='#'+page?a.setAttribute('aria-current','page'):a.removeAttribute('aria-current'));
 render();window.scrollTo(0,0);
}
window.onhashchange=navigate;
$('#filters').onclick=e=>{if(e.target.dataset.key){filter=e.target.dataset.key;render()}};
$('#cards').onclick=e=>{
 const b=e.target.closest('[data-card]');if(b)details(shown[b.dataset.card]);
 if(e.target.id==='reset'){location.hash='biblioteca';navigate()}
};
query.oninput=render;$('#order').onchange=render;
window.onkeydown=e=>{if(!panel.open&&e.key==='/'&&document.activeElement!==query){e.preventDefault();query.focus()}};
function details(t){
 if(t.ticket)return serverDetails(t);
 const example=t.art!=null;
 openDialog(head(example?'Exemplo':'Detalhes')+'<div class="row detail">'+poster(t)+'<div><h2>'+esc(t.title)+'</h2><span class="muted">'+[types[t.kind],t.year,states[t.status],t.percent+'%'].filter(Boolean).map(esc).join(' · ')+'</span></div></div><p>'+esc(t.description)+'</p>'+
 (t.art===0||t.fileCount?'<button class="primary" id="view">'+(t.kind==='MANGA'?'Ler':'Assistir')+'</button>':'')+
 (example?'<p class="muted">Título fictício da coleção de exemplo.</p>':'<button class="secondary" id="edit">Editar título e progresso</button><button class="danger" id="remove">Remover da biblioteca</button>'));
 if($('#view'))$('#view').onclick=()=>view(t);
 if(example)return;
 if(t.webSource)extensions.attach(t);
 if(t.nativeSource)nativeSources.attach(t);
 if(t.kind!=='MANGA'&&/^tt\d+$/.test(t.id))attachOnline(t);
 $('#edit').onclick=()=>editor(t);
 $('#remove').onclick=async()=>{
  if(!confirm('Remover “'+t.title+'” e os arquivos salvos para esta obra neste navegador?'))return;
  try{
   if(t.fileCount)await media(t.id,null);
   save(items.filter(a=>a!==t));panel.close();
  }catch{alert('Não foi possível remover o título.')}
 };
}
function options(obj,val){
 return Object.entries(obj).map(([k,v])=>'<option value="'+k+'" '+(k===val?'selected':'')+'>'+v+'</option>').join('');
}
function editor(t){
 openDialog(head(t?'Editar título':'Adicionar título')+
 '<form><label>Título<input name="title" maxlength="180" required autofocus value="'+esc(t?.title)+'"></label>'+
 '<div class="row"><label>Formato<select name="kind">'+options(types,t?.kind)+'</select></label><label>Ano<input name="year" type="number" min="1" max="9999" value="'+esc(t?.year)+'"></label></div>'+
 '<label>URL da capa (opcional)<input name="cover" type="url" pattern="https://.+" placeholder="https://…" value="'+esc(t?.cover)+'"></label>'+
 '<label>Sinopse<textarea name="description" rows="2" maxlength="4000">'+esc(t?.description)+'</textarea></label>'+
 '<div class="row"><label>Status<select name="status">'+options(states,t?.status)+'</select></label><label>Progresso (%)<input type="number" name="percent" min="0" max="100" required value="'+(t?.percent||0)+'"></label></div>'+
 '<label id="fileLabel"></label><small class="muted">Os arquivos ficam neste navegador. O backup inclui apenas os dados da biblioteca.</small><button class="primary">Salvar</button></form>');
 const form=panel.querySelector('form'),f=form.elements;
 function fileInput(){
  const manga=f.kind.value==='MANGA';
  $('#fileLabel').innerHTML=(t?.fileCount?'Substituir arquivos':'Anexar')+(manga?' · páginas em ordem de nome':' · vídeo compatível com o navegador')+' (opcional)<input type="file" name="files" '+(manga?'multiple accept="image/jpeg,image/png,image/webp,image/avif"':'accept="video/*"')+'>';
 }
 fileInput(); f.kind.onchange=fileInput;
 f.status.onchange=()=>{if(f.status.value==='COMPLETED')f.percent.value=100;else if(f.percent.value==='100')f.percent.value=0};
 f.percent.oninput=()=>{f.status.value=+f.percent.value===100?'COMPLETED':+f.percent.value?'IN_PROGRESS':'PLAN'};
 form.onsubmit=async e=>{
  e.preventDefault();
  const files=Array.from(f.files.files).sort((a,b)=>a.name.localeCompare(b.name,'pt',{numeric:true}));
  const title=f.title.value.trim(),kind=f.kind.value;
  if(!title)return alert('Preencha o título.');
  if(t?.fileCount&&!files.length&&(t.kind==='MANGA')!==(kind==='MANGA'))return alert('Anexe um arquivo compatível com o novo formato.');
  if(files.some(file=>kind==='MANGA'?!/^image\/(jpeg|png|webp|avif)$/.test(file.type):!file.type.startsWith('video/')))return alert('Formato de arquivo incompatível.');
  const id=t?.id||crypto.randomUUID();
  const item={added:Date.now(),updated:0,...t,id,title,kind,year:f.year.value,cover:f.cover.value,description:f.description.value,status:f.status.value,percent:+f.percent.value};
  if(item.percent!==t?.percent||files.length){
   delete item.position; delete item.unit;
   if(item.percent||t?.percent)item.updated=Date.now();
  }
  if(files.length)item.fileCount=files.length;
  form.querySelector('button').disabled=true;
  try{
   if(files.length)await media(id,files);
   save([item,...items.filter(x=>x.id!==id)]);
   panel.close();query.value='';filter='ALL';slide=0;
   if(page==='historico')location.hash='biblioteca';
   notify('Título salvo');
  }catch{alert('Falha ao salvar. Confira o espaço disponível e as permissões de armazenamento.');form.querySelector('button').disabled=false}
 };
}
$('#add').onclick=()=>editor();
function record(t,position,percent,unit){
 try{update(t,{position,percent,unit,status:percent===100?'COMPLETED':'IN_PROGRESS'})}
 catch{alert('Não foi possível salvar o progresso neste navegador.')}
}
async function view(t){
 let files;
 try{files=t.art===0?stories:await media(t.id)}catch{}
 if(!files?.length)return alert('Arquivo indisponível. Edite o título e anexe o arquivo novamente.');
 openDialog(head(t.title)+'<div id="screen"></div>','viewer');
 const target=$('#screen');
 if(t.kind==='MANGA'){
  let i=t.percent===100?0:Math.min(files.length-1,t.position??Math.max(0,Math.round(t.percent*files.length/100)-1));
  function turn(n){
   i=Math.min(files.length-1,Math.max(0,n));
   urls.forEach(u=>URL.revokeObjectURL(u));urls=[];
   if(t.art===0)target.innerHTML='<div class="storyArt" style="background-image:url(vale.jpg);background-position:'+[82,30,58,95][i]+'% center"></div><p class="story">'+stories[i]+'</p>';
   else{
    const img=new Image();img.alt='Página '+(i+1);img.src=URL.createObjectURL(files[i]);urls.push(img.src);target.replaceChildren(img);
   }
   target.insertAdjacentHTML('beforeend','<div class="row"><button class="secondary" id="prev">Anterior</button><span>'+(i+1)+' / '+files.length+'</span><button class="secondary" id="next">'+(i===files.length-1?'Fechar':'Próxima')+'</button></div>');
   $('#prev').disabled=!i;$('#prev').onclick=()=>turn(i-1);
   $('#next').onclick=()=>i===files.length-1?panel.close():turn(i+1);
   record(t,i,Math.round(100*(i+1)/files.length),'Pág. '+(i+1));
  }
  turn(i);
  let touch;
  target.ontouchstart=e=>{touch=e.touches.length===1?e.touches[0]:null};
  target.ontouchend=e=>{
   if(!touch||e.touches.length)return;
   const dx=e.changedTouches[0].clientX-touch.clientX;
   const dy=e.changedTouches[0].clientY-touch.clientY;
   if(Math.abs(dx)>55&&Math.abs(dx)>Math.abs(dy)*2)turn(i+(dx<0?1:-1));
   touch=null;
  };
  panel.onkeydown=e=>{if(['ArrowLeft','ArrowRight'].includes(e.key)){e.preventDefault();turn(i+(e.key==='ArrowRight'?1:-1))}};
  panel.addEventListener('close',()=>panel.onkeydown=null,{once:true});
 }else{
  const video=document.createElement('video');video.controls=true;video.playsInline=true;
  video.src=URL.createObjectURL(files[0]);urls.push(video.src);target.append(video);
  video.onloadedmetadata=()=>{if(t.percent<100)video.currentTime=t.position??video.duration*t.percent/100};
  video.onerror=()=>target.append('Formato não suportado por este navegador.');
  let last=0;
  function storeTime(){
   if(!Number.isFinite(video.duration)||!video.duration)return;
   last=Date.now();
   record(t,video.currentTime,video.ended?100:Math.min(99,Math.floor(video.currentTime/video.duration*100)),Math.floor(video.currentTime/60)+' min');
  }
  video.ontimeupdate=()=>{if(Date.now()-last>4000)storeTime()};
  video.onpause=video.onended=storeTime;
  panel.addEventListener('close',()=>{storeTime();video.pause();video.removeAttribute('src');video.load()},{once:true});
 }
}
function settings(){
 openDialog(head('Configurações')+'<p>Biblioteca local · '+items.length+' títulos</p><p class="muted">Os dados ficam neste navegador. Limpar os dados do site remove a biblioteca e os arquivos salvos.</p><button class="secondary" id="restore">Importar backup JSON</button><button class="secondary" id="export">Exportar backup web</button><p class="muted">A importação aceita biblioteca e progresso do Tsumugi para Android, PC ou Web. A exportação web não inclui arquivos, extensões, preferências ou histórico detalhado. Use-a apenas na versão web.</p><p class="muted">Tsumugi Web · <a href="LICENSE.txt" target="_blank" rel="noopener">GPL v3</a></p>');
 $('#restore').insertAdjacentHTML('beforebegin','<button class="primary" id="serverSettings">Tsumugi Server</button>');
 $('#serverSettings').onclick=serverSettings;
 $('#restore').onclick=()=>$('#json').click();
 $('#export').disabled=!items.length;
 $('#export').onclick=()=>{
  const library=items.map(({fileCount,...entry})=>entry);
  const a=document.createElement('a');
  a.href=URL.createObjectURL(new Blob([JSON.stringify({webVersion:1,library},null,2)],{type:'application/json'}));
  a.download='tsumugi-web-'+new Date().toISOString().slice(0,10)+'.json';
  a.click();setTimeout(()=>URL.revokeObjectURL(a.href),5000);
 };
}
$('#settings').onclick=settings;
$('#backup').onclick=()=>$('#json').click();
function parseBackup(raw){
 if(!Array.isArray(raw?.library)||!raw.library.length||raw.library.length>20000)throw Error();
 const web=raw.webVersion===1;
 if(!web&&raw.schemaVersion>4)throw Error();
 const progress=new Map((raw.progress||[]).map(p=>[p.mediaId,p]));
 const clean=(x,n=200)=>typeof x==='string'?x.slice(0,n):'';
 const num=x=>typeof x==='number'&&Number.isFinite(x)&&x>=0?x:0;
 return raw.library.map(t=>{
  const p=web?t:progress.get(t.id);
  const kind=web?t.kind:t.type==='MANGA'?'MANGA':t.type==='VIDEO'?t.subtype||'MOVIE':null;
  if(!Object.hasOwn(types,kind)||!clean(t.title).trim()||!clean(t.id))throw Error();
  const status=Object.hasOwn(states,t.status)?t.status:'PLAN';
  const percent=Math.min(100,Math.round(num(p?.percent??(status==='COMPLETED'?100:0))));
  return {id:clean(t.id,4608),kind,title:clean(t.title),year:clean(t.year,8),description:clean(t.description,4000),
   cover:safeURL(web?t.cover:t.coverUrl),backdrop:safeURL(web?t.backdrop:t.backdropUrl),
   added:num(web?t.added:t.addedAt),updated:num(web?t.updated:p?.updatedAt||t.lastOpenedAt),
   webSource:web?clean(t.webSource,512):'',webUrl:web?safeURL(t.webUrl):'',
   nativeSource:web?clean(t.nativeSource,160):'',nativeId:web?clean(t.nativeId,4096):'',
   status,percent,unit:clean(web?t.unit:p?.unitLabel),onlineUnit:clean(web?t.onlineUnit:p?.episodeId,4096),
   position:web&&Number.isFinite(t.position)?(kind==='MANGA'?Math.floor(num(t.position)):num(t.position)):undefined};
 });
}
$('#json').onchange=async e=>{
 const file=e.target.files[0];e.target.value='';if(!file)return;
 try{
  if(file.size>32*1024*1024)throw Error();
  const imported=parseBackup(JSON.parse(await file.text()));
  const ids=new Set(items.map(i=>i.id));
  const add=imported.filter(i=>{if(ids.has(i.id))return false;ids.add(i.id);return true});
  if(!add.length)return alert('Esses títulos já estão na biblioteca.');
  if(!confirm('Adicionar '+add.length+' títulos? Os títulos existentes serão mantidos. Capas externas poderão ser carregadas dos endereços HTTPS do backup.'))return;
  save([...items,...add]);panel.close();location.hash='biblioteca';navigate();notify('Backup importado');
 }catch{alert('Não foi possível importar. Confira o formato JSON, o limite de 32 MB e o espaço disponível.')}
};
navigate();
if(location.protocol==='https:'&&'serviceWorker' in navigator)navigator.serviceWorker.register('./sw.js').catch(()=>notify('Modo offline indisponível.'));
