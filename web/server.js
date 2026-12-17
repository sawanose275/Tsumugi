'use strict';
// Keep the key in memory and server titles out of local backups and the offline cache.
let connection=null, socket=null, pulse=null, refreshId=0, libraryRows=[], pendingProgress=Promise.resolve();
const localAdd=$('#add').onclick;
const originDefault=/^https?:$/.test(location.protocol)&&location.pathname==='/'?location.origin:'http://127.0.0.1:8080';
const section=document.createElement('section');
section.id='online';section.hidden=true;$('#hero').before(section);
section.innerHTML='<div class="row"><strong>Tsumugi Server</strong><button class="secondary" id="remoteHome">Biblioteca</button><button class="secondary" id="catalogs">Buscar nas fontes</button><button id="options">Conexão</button></div><p role="status" id="netState"></p>';
$('#options').onclick=$('#connect').onclick=serverSettings;
$('#catalogs').onclick=searchSources;
$('#remoteHome').onclick=()=>reloadRemote(true);
const statusText=text=>$('#netState').textContent=text;
async function api(route,body={},client=connection){
 if(!client)throw Error('Conecte o servidor primeiro.');
 const res=await fetch(client.url+'/api/'+route,{
  method:'POST',cache:'no-store',redirect:'error',credentials:'omit',referrerPolicy:'no-referrer',
  headers:{'Content-Type':'application/json',Authorization:'Bearer '+client.key},
  body:JSON.stringify(body),signal:AbortSignal.timeout(50000)
 });
 if(!res.ok)throw Error(({401:'Chave inválida.',403:'Origem não autorizada no servidor.',404:'Seleção expirada. Atualize a biblioteca ou repita a busca.',429:'Servidor ocupado. Tente novamente.',502:'Não foi possível consultar a fonte.',504:'A fonte demorou para responder.'})[res.status]||'Pedido recusado pelo servidor.');
 return res.json();
}
function message(e){
 return e instanceof TypeError?'Não foi possível conectar. Confira o endereço, a rede e a origem autorizada.':e.message;
}
function row(t){
 const kind=t.type==='MANGA'?'MANGA':t.subtype||'MOVIE';
 if(!Object.hasOwn(types,kind)||typeof t.ticket!=='string'||typeof t.title!=='string')throw Error('Resposta incompatível.');
 return {...t,kind,cover:safeURL(t.coverUrl),backdrop:safeURL(t.backdropUrl),status:Object.hasOwn(states,t.status)?t.status:'PLAN',
  percent:Math.max(0,Math.min(100,Number(t.progress?.percent)||0)),unit:t.progress?.unit,added:t.addedAt,updated:t.progress?.updated||t.lastOpenedAt||0};
}
function showRemote(rows,label){
 remoteItems=rows;query.value='';filter='ALL';slide=0;
 render();statusText(label);
}
async function reloadRemote(show=false){
 const request=++refreshId;
 try{
  const result=await api('library');
  if(request!==refreshId)return;
  const wasLibrary=remoteItems===libraryRows;
  libraryRows=result.items.map(row);
  if(wasLibrary||show){
   remoteItems=libraryRows;
   if(show){location.hash='biblioteca';showRemote(libraryRows,'Biblioteca do servidor')}
   else render();
  }
 }catch(e){if(request===refreshId)statusText(message(e))}
}
function stopConnection(){
 ++refreshId;connection=null;clearInterval(pulse);
 if(socket){socket.onclose=null;socket.close();socket=null}
 section.hidden=true;remoteItems=null;libraryRows=[];
 $('#add').onclick=localAdd;$('#add span').textContent='Adicionar';
 $('#add').setAttribute('aria-label','Adicionar título');$('#backup').hidden=false;
 navigate();
}
function watch(client){
 const ws=new WebSocket(client.url.replace(/^http/,'ws')+'/api/events');socket=ws;
 ws.onopen=()=>{if(connection===client)ws.send(client.key)};
 ws.onmessage=e=>{if(connection===client&&(e.data==='changed'||e.data==='ready'))reloadRemote()};
 ws.onclose=()=>{if(connection===client){clearInterval(pulse);statusText('Atualização automática pausada. Use Biblioteca para atualizar.')}};
 pulse=setInterval(()=>{if(ws.readyState===1)ws.send('ping')},25000);
}
function serverSettings(){
 if(connection){
  openDialog(head('Tsumugi Server')+'<p>'+esc(connection.url)+'</p><p class="muted">'+connection.count+' addons Stremio · Extensões do computador '+(connection.ext?'permitidas':'desligadas')+'</p><button class="primary" id="find">Buscar nas fontes</button><button class="secondary" id="leave">Desconectar e voltar ao acervo local</button>');
  $('#find').onclick=searchSources;$('#leave').onclick=()=>{panel.close();stopConnection()};return;
 }
 openDialog(head('Conectar ao Tsumugi Server')+'<p class="muted">Ative o servidor nas configurações do computador. A chave fica apenas nesta aba até recarregar ou desconectar.</p><form><label>Endereço do servidor<input type="url" name="endpoint" required value="'+esc(originDefault)+'"></label><label>Chave de acesso<input type="password" name="key" autocomplete="off" required placeholder="Cole a chave do servidor"></label><p class="muted" role="alert"></p><button class="primary">Conectar</button></form>');
 const form=panel.querySelector('form');
 form.onsubmit=async e=>{
  e.preventDefault();const button=form.querySelector('button');button.disabled=true;
  const info=form.querySelector('p'); info.textContent='Conectando…';
  try{
   const addr=new URL(form.elements.endpoint.value);
   if(addr.username||addr.password||addr.pathname!=='/'||addr.search||addr.hash||
      !(addr.protocol==='https:'||addr.protocol==='http:'&&(['localhost','127.0.0.1'].includes(addr.hostname)||addr.origin===location.origin)))throw Error('Use HTTPS para um servidor remoto e informe apenas a origem, sem caminho.');
   const client={url:addr.origin,key:form.elements.key.value.trim()};
   const result=await api('status',{},client);
   if(result.version!==1)throw Error('Versão do servidor incompatível.');
   const list=await api('library',{},client);
   if(!form.isConnected||!panel.open)return;
   libraryRows=list.items.map(row);
   connection={...client,count:Number(result.addons),ext:!!result.extensions};
   panel.close();section.hidden=false;$('#backup').hidden=true;
   $('#add').onclick=searchSources;$('#add span').textContent='Fontes';$('#add').setAttribute('aria-label','Buscar nas fontes');
   showRemote(libraryRows,'Biblioteca do servidor');
   try{watch(connection)}catch{statusText('Use Biblioteca para atualizar.')}
  }catch(err){info.textContent=message(err);button.disabled=false}
 };
}
async function searchSources(){
 openDialog(head('Buscar nas fontes')+'<form><label>Fonte<select name="source"><option>Carregando…</option></select></label><label>Título<input type="search" name="term" maxlength="160" required autofocus></label><p class="muted" role="alert"></p><button disabled class="primary">Buscar</button></form>');
 const form=panel.querySelector('form'),button=form.querySelector('button'),info=form.querySelector('p');
 try{
  const result=await api('sources');
  const select=form.elements.source;select.replaceChildren();
  result.items.forEach(s=>select.add(new Option(s.name,s.id)));
  button.disabled=false;
 }catch(e){info.textContent=message(e)}
 form.onsubmit=async e=>{
  e.preventDefault();const term=form.elements.term.value.trim();if(!term)return;
  button.disabled=true;info.textContent='Consultando a fonte…';
  try{
   const reply=await api('search',{source:form.elements.source.value,query:term});
   if(!form.isConnected||!panel.open)return;
   if(!reply.items.length){info.textContent='Sem resultados disponíveis nesta fonte.';return}
   const results=reply.items.map(row);panel.close();location.hash='biblioteca';showRemote(results,'Resultados para “'+term+'”');
  }catch(err){info.textContent=message(err)}finally{button.disabled=false}
 };
}
function serverDetails(t){
 const saved=libraryRows.find(i=>i.id===t.id);
 openDialog(head('Tsumugi Server')+'<div class="row detail">'+poster(t)+'<div><h2>'+esc(t.title)+'</h2>'+esc(types[t.kind])+'</div></div><p>'+esc(t.description)+'</p><p id="feedback" class="muted" role="status"></p><div id="choices"></div>'+
 (saved?'<button id="units" class="primary">'+(t.kind==='MANGA'?'Ver capítulos':'Ver opções de vídeo')+'</button>':'<button id="favorite" class="primary">Adicionar à biblioteca do servidor</button>'));
 const feedback=$('#feedback'),choices=$('#choices');
 if(!saved){
  $('#favorite').onclick=async e=>{
   const btn=e.currentTarget;btn.disabled=true;
   try{
    await api('favorite',{ticket:t.ticket});await reloadRemote();
    if(choices.isConnected){panel.close();notify('Título salvo no servidor')}
   }catch(err){feedback.textContent=message(err);btn.disabled=false}
  };
  return;
 }
 $('#units').onclick=async e=>{
  const button=e.currentTarget;button.disabled=true;feedback.textContent='Consultando…';
  try{
   const result=await api('units',{ticket:saved.ticket});
   if(!result.items.length){feedback.textContent='Este catálogo não forneceu capítulos ou episódios compatíveis.';return}
   button.hidden=true;feedback.textContent='';
   const select=document.createElement('select');select.setAttribute('aria-label','Capítulo ou episódio');
   result.items.forEach((u,i)=>select.add(new Option(u.name,i,false,u.id===saved.progress?.unitId)));
   const play=document.createElement('button');play.className='primary';play.textContent='Abrir';
   const links=document.createElement('div');choices.append(select,play,links);
   select.onchange=()=>links.replaceChildren();
   play.onclick=async()=>{
    const unit=result.items[+select.value];play.disabled=true;select.disabled=true;
    links.replaceChildren();feedback.textContent='Carregando…';
    try{
     const data=await api('play',{ticket:unit.ticket});
     if(!choices.isConnected||!panel.open)return;
     feedback.textContent='';
     if(data.pages?.length&&data.pages.every(safeURL))return readPages(saved,unit,data.pages);
     for(const stream of data.streams||[]){
      if(!safeURL(stream.url))continue;
      const b=document.createElement('button');b.className='secondary';b.textContent=stream.name+' · '+stream.title;
      b.onclick=()=>playVideo(saved,unit,stream.url);links.append(b);
     }
     if(!links.childElementCount)feedback.textContent='Nenhuma mídia HTTPS compatível. Confira se há fontes de reprodução habilitadas no servidor.';
    }catch(err){feedback.textContent=message(err)}finally{play.disabled=false;select.disabled=false}
   };
  }catch(err){feedback.textContent=message(err)}finally{button.disabled=false}
 };
}
function sendProgress(unit,position,duration){
 const client=connection;
 pendingProgress=pendingProgress.then(()=>api('progress',{ticket:unit.ticket,position,duration},client))
  .catch(()=>{if(connection===client)statusText('O progresso não foi salvo. Atualize a biblioteca e confira a conexão.')});
}
function readPages(t,unit,pages,reportProgress=sendProgress){
 let index=t.progress?.unitId===unit.id?Math.max(0,Math.min(pages.length-1,Number(t.progress.position)||0)):0;
 openDialog(head(unit.name)+'<div id="sheet"></div><div class="row"><button class="secondary" id="backPage">Anterior</button><span id="counter"></span><button class="secondary" id="forward">Próxima</button></div>','viewer');
 function turn(delta){
  index=Math.max(0,Math.min(pages.length-1,index+delta));const n=index;
  const img=new Image();img.alt='Página '+(n+1);
  img.onload=()=>{if(img.isConnected&&panel.open)reportProgress(unit,n,pages.length)};
  img.onerror=()=>{img.alt='A fonte recusou a imagem ou ela está indisponível.'};
  $('#sheet').replaceChildren(img);img.src=pages[n];$('#counter').textContent=(n+1)+' / '+pages.length;
  $('#backPage').disabled=!n;$('#forward').disabled=n===pages.length-1;
 }
 $('#backPage').onclick=()=>turn(-1);$('#forward').onclick=()=>turn(1);
 panel.onkeydown=e=>{if(e.key==='ArrowRight')turn(1);if(e.key==='ArrowLeft')turn(-1)};
 panel.addEventListener('close',()=>panel.onkeydown=null,{once:true});turn(0);
}
function playVideo(t,unit,url,reportProgress=sendProgress){
 openDialog(head(unit.name)+'<video controls playsinline></video><p class="muted"></p>','viewer');
 const video=panel.querySelector('video'),error=panel.querySelector('p');
 video.onloadedmetadata=()=>{if(t.progress?.unitId===unit.id&&t.progress.percent<100)video.currentTime=t.progress.position};
 let last=0;
 function report(){
  if(Number.isFinite(video.duration)&&video.duration>0){
   last=Date.now();reportProgress(unit,video.ended?Math.ceil(video.duration):Math.floor(video.currentTime),Math.ceil(video.duration));
  }
 }
 video.onerror=()=>error.textContent='A fonte recusou o vídeo ou o formato não é compatível com o navegador.';
 video.ontimeupdate=()=>{if(Date.now()-last>10000)report()};video.onpause=video.onended=report;
 panel.addEventListener('close',()=>{report();video.onpause=null;video.pause();video.removeAttribute('src');video.load()},{once:true});
 video.src=url;
}
