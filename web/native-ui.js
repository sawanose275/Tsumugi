'use strict';
const nativeSources=(()=>{
 const key=base+':nativeSources',catalog=TsumugiNative.list();
 let active=new Set();
 try{active=new Set(JSON.parse(localStorage.getItem(key)||'[]').filter(id=>catalog.some(a=>a.id===id)))}catch{}
 const engine=TsumugiNative.create((url,limit)=>extensions.fetchPublic(url,limit));
 const find=id=>catalog.find(x=>x.id===id);
 function enabled(id){return active.has(id)}
 function enable(id,value=true){
  if(!find(id))throw Error('Fonte nativa desconhecida.');
  const next=new Set(active);if(value)next.add(id);else next.delete(id);
  localStorage.setItem(key,JSON.stringify([...next]));active=next;
 }
 function control(label,fn,style='secondary'){
  const b=document.createElement('button');b.type='button';b.className=style;b.textContent=label;b.onclick=fn;return b;
 }
 function text(el,value,cls='muted'){const p=document.createElement('p');p.textContent=value;p.className=cls;el.append(p);return p}
 function backupControls(section,repo){
  const packages=Object.keys(repo.selected||{}),supported=packages.filter(pkg=>TsumugiNative.match(pkg).length);
  text(section,supported.length+' de '+packages.length+' pacotes têm uma versão nativa nesta edição.');
  for(const pkg of supported)for(const id of TsumugiNative.match(pkg)){
   const source=find(id),b=control('',()=>{
    try{enable(id,!enabled(id));draw()}catch(e){b.textContent=e.message}
   });
   function draw(){b.textContent=(enabled(id)?'Desativar ':'Ativar versão web · ')+source.name;}
   draw();section.append(b);
  }
 }
 function manager(){
  openDialog(head('Fontes nativas')+'<p class="muted">Ative as fontes que deseja consultar. Os adaptadores desta edição não exigem instalar APKs. Algumas origens exigem seu relay CORS.</p><div id="nativeInstalled"></div>','extensionDialog');
  const box=$('#nativeInstalled');
  for(const a of catalog){
   const section=document.createElement('section');box.append(section);
   text(section,a.name,'');
   text(section,(a.mode==='reader'?'Busca e leitor':a.mode==='external-menu'?'Busca e menus · abre a fonte para assistir':'Busca e episódios · reprodução quando houver mídia direta')+' · '+(enabled(a.id)?'Ativa':'Desativada'));
   section.append(control(enabled(a.id)?'Desativar':'Ativar',()=>{
    try{enable(a.id,!enabled(a.id));manager()}catch(e){text(section,e.message)}
   }));
  }
  const prefixes=[...new Set(catalog.filter(a=>enabled(a.id)).flatMap(a=>a.relayPrefixes))];
  if(prefixes.length){
   const details=document.createElement('details'),summary=document.createElement('summary');
   summary.textContent='Configuração do relay para fontes ativas';
   const input=document.createElement('textarea');input.readOnly=true;input.rows=4;input.value=prefixes.join(',');input.setAttribute('aria-label','ALLOWED_PREFIXES');
   details.append(summary);text(details,'Use este conteúdo na variável ALLOWED_PREFIXES do seu Worker. ALLOWED_ORIGIN deve conter a origem HTTPS do seu Tsumugi Web.');details.append(input);box.append(details);
  }
  box.append(control('Configurar outras fontes / CORS',()=>extensions.manager()),control('Voltar à busca',directSearch));
 }
 function addOptions(select){
  for(const a of catalog)if(enabled(a.id))select.add(new Option(a.name+' · '+types[a.kind],'native:'+a.id));
 }
 async function lookup(id,q){
  const source=find(id);if(!source||!enabled(id))throw Error('Fonte desativada.');
  const rows=await engine.search(id,q);
  return rows.map(r=>{
   const item=listing('native:'+id+':'+r.id,r.title,source.kind,r.year,r.cover,r.description);
   item.nativeSource=id;item.nativeId=r.id;return item;
  });
 }
 function external(container,url){
  if(!safeURL(url))return;
  const a=document.createElement('a');a.className='secondary';a.href=url;a.target='_blank';a.rel='noopener noreferrer';a.textContent='Abrir página da fonte';container.append(a);
 }
 function attach(t){
  const source=find(t.nativeSource);
  if(!source){
   const notice=document.createElement('p');notice.className='muted';
   notice.textContent='Adaptador ausente nesta edição. O título e o progresso continuam salvos.';
   $('#edit').before(notice);return;
  }
  const b=control(t.kind==='MANGA'?'Ler pela fonte':'Assistir pela fonte',async()=>{
   if(!source||!enabled(source.id))return manager();
   openDialog(head(t.title)+'<p class="muted" role="status">Carregando capítulos ou episódios.</p><div id="nativeUnits"></div>');
   const info=panel.querySelector('[role=status]'),box=$('#nativeUnits');
   try{
    const units=await engine.units(source.id,t.nativeId);
    if(!box.isConnected||!panel.open)return;
    if(!units.length)throw Error('Nenhuma unidade disponível.');
    info.textContent=source.name+' · '+units.length+' unidades';
    const select=document.createElement('select');select.setAttribute('aria-label','Capítulo ou episódio');
    for(const [i,u] of units.entries())select.add(new Option(u.name,i,false,t.onlineUnit===u.id));
    const results=document.createElement('div');
    const go=control('Abrir',async()=>{
     const unit=units[+select.value];if(!unit)return;
     results.replaceChildren();info.textContent='Carregando mídia.';go.disabled=select.disabled=true;
     try{
      const media=await engine.media(source.id,unit);
      if(!box.isConnected||!panel.open)return;
      const progress={unitId:t.onlineUnit,position:t.position,percent:t.percent};
      function report(u,pos,duration){
       t.onlineUnit=u.id;
       record(t,pos,Math.floor((pos+(t.kind==='MANGA'?1:0))*100/duration),u.name+(t.kind==='MANGA'?' · Pág. '+(pos+1):''));
      }
      if(media.pages?.length)return readPages({progress},unit,media.pages,report);
      for(const [i,url] of (media.videos||[]).entries())results.append(control('Vídeo '+(i+1),()=>playVideo({progress},unit,url,report)));
      if(media.external)external(results,media.external);
      info.textContent=media.videos?.length?'Selecione a opção de reprodução.':media.external?'A fonte disponibiliza esta unidade na sua página.':'Nenhuma mídia direta disponível.';
     }catch(e){info.textContent=directError(e)+(e instanceof TypeError?' Configure o relay em Extensões web.':'')}finally{go.disabled=select.disabled=false}
    },'primary');
    select.onchange=()=>results.replaceChildren();box.append(select,go,results);
   }catch(e){info.textContent=directError(e)}
  },'primary');
  $('#edit').before(b);
 }
 return {available:catalog.length>0,addOptions,lookup,attach,manager,backupControls,enable,enabled};
})();
