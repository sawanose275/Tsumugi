'use strict';
// Values from TsumugiTheme.kt, dark and light.
const palettes={"TSUMUGI_BOTANICAL":[["#111211","#1B1E1B","#262A26","#ECEEEB","#8C948B","#7EB88A","#0D1710","#E56B6F"],["#F6F6F3","#EBECE7","#FFFFFF","#161816","#656A65","#2E6F40","#FFFFFF","#BF3B3B"]],
"CATPPUCCIN":[["#1E1E2E","#2A2B3D","#36384F","#CDD6F4","#A6ADC8","#CBA6F7","#11111B","#F38BA8"],["#EFF1F5","#E3E6EE","#FFFFFF","#4C4F69","#616478","#8437E8","#FFFFFF","#CD0F38"]],
"TOKYO_NIGHT":[["#1A1B26","#24283B","#303650","#C0CAF5","#97A1CA","#7AA2F7","#10131F","#F7778E"],["#E9EBF2","#DBDFF0","#F8F9FC","#2F354F","#58607E","#34548A","#FFFFFF","#8C4351"]],
"ROSE_PINE":[["#191724","#26233A","#332F4D","#E0DEF4","#9D9AB4","#EBBCBA","#191724","#EC7495"],["#FAF4ED","#F0E7DE","#FFFDFB","#575279","#67647D","#935956","#FFFFFF","#985467"]],
"GRUVBOX_RETRO":[["#1D2021","#282828","#3C3836","#EBDBB2","#B0A390","#FE8019","#1D2021","#FC7B6C"],["#FBF1C7","#EBDBB2","#FFF8DC","#3C3836","#665C54","#A0460A","#FFFFFF","#BC211B"]],
"DECAY_GREEN":[["#0D0F18","#151926","#20263A","#D0D8E4","#8690A8","#78DBA9","#0A1410","#E1666C"],["#EEF5F2","#DFEBE6","#FFFFFF","#14211D","#526A63","#197753","#FFFFFF","#BD383E"]],
"MATERIAL_SAKURA":[["#1A1419","#261E25","#352A34","#F6EAF1","#A994A1","#F4A6C1","#240F17","#F2708A"],["#FDF4F7","#F5E3EB","#FFFFFF","#3B242E","#7C5D6B","#A7476C","#FFFFFF","#BE2D4E"]],
"NORDIC_BLUE":[["#242933","#2E3440","#3B4252","#ECEFF4","#A6B1C5","#88C0D0","#172026","#D89FA4"],["#ECEFF4","#DFE5EF","#F9FBFD","#2E3440","#59657A","#4C688B","#FFFFFF","#9C4F56"]],
"GRAPHITE_MONO":[["#101012","#1C1C1F","#2A2A2E","#F4F4F6","#94949C","#F4F4F6","#101012","#E57373"],["#F5F5F6","#E7E7EA","#FFFFFF","#141416","#65656C","#18181B","#FFFFFF","#C62828"]],
"SYNTH_WAVE":[["#161124","#221A36","#30244D","#F4ECFF","#9E8FC2","#FF6AC1","#1F0A18","#FF5C8A"],["#F6F2FC","#EAE1F7","#FFFFFF","#231838","#6B598C","#B4317D","#FFFFFF","#C41C60"]],
"BAD_BLOOD":[["#110D0E","#1C1517","#2A2023","#F4EAEB","#9E868B","#F05869","#21090E","#FF4D63"],["#FAF2F3","#F0E1E3","#FFFFFF","#241215","#78585E","#B91C32","#FFFFFF","#B91C32"]],
"TIDAL":[["#071921","#0E2834","#193B48","#E3FAFF","#B4D6DF","#5EEAD4","#003830","#F38BA8"],["#F0FCFD","#DCF3F6","#FAFFFF","#092832","#315565","#006C66","#FFFFFF","#D20F39"]],
"AMBER":[["#181310","#261F1B","#382C23","#FFF2DD","#E1CBB2","#FFC067","#301B00","#F38BA8"],["#FFF8EF","#F5E9DB","#FFFDF9","#302014","#684E39","#914A0A","#FFFFFF","#D20F39"]],
"EVERFOREST":[["#232A2E","#2D353B","#3A454B","#D3C6AA","#AAB5AD","#A7C080","#1A2218","#EB9A9B"],["#FDF6E3","#EFE7D1","#FFFBF0","#4B565C","#60685F","#5C6F12","#FFFFFF","#B63E3C"]]};
const prefKey=base+':preferences';
const pref={theme:'TSUMUGI_BOTANICAL',mode:'dark',direction:1,speed:1,compact:false,exclude:'',recommended:true,addons:false,catalogs:['IMDb','AniList','MyAnimeList'],order:['IMDb','AniList','MyAnimeList']};
try{const stored=JSON.parse(localStorage.getItem(prefKey));for(const k of Object.keys(pref))if(stored&&typeof stored[k]===typeof pref[k]&&Array.isArray(stored[k])===Array.isArray(pref[k]))pref[k]=stored[k]}catch{}
const preferences=(()=>{
 const system=matchMedia('(prefers-color-scheme: light)');
 let group='ALL',section='sources';
 const host=$('#prefs');
 function apply(){
  const light=pref.mode==='light'||pref.mode==='auto'&&system.matches;
  const root=document.documentElement,colors=(palettes[pref.theme]||palettes.TSUMUGI_BOTANICAL)[+light];
  ['bg','panel','raised','text','sub','mint','ink','danger'].forEach((key,i)=>root.style.setProperty('--'+key,colors[i]));
  root.style.colorScheme=light?'light':'dark';
  root.classList.toggle('compact',pref.compact);
  document.querySelector('meta[name=theme-color]').content=colors[0];
 }
 apply();system.addEventListener('change',apply);
 function commit(){
  try{localStorage.setItem(prefKey,JSON.stringify(pref))}catch{notify('Não foi possível salvar as preferências.')}
  apply();
 }
 function move(list,i,by){
  const copy=list.slice();copy.splice(i+by,0,copy.splice(i,1)[0]);return copy;
 }
 function row(name,hint=''){
  const r=document.createElement('div');r.className='settingRow';
  r.innerHTML='<div><strong>'+esc(name)+'</strong><small>'+esc(hint)+'</small></div>';
  $('#prefContent').append(r);return r;
 }
 function button(r,label,click,style='secondary'){
  const b=document.createElement('button');b.type='button';b.className=style;b.textContent=label;b.onclick=click;r.append(b);return b;
 }
 function toggle(r,on,fn){
  const input=document.createElement('input');input.type='checkbox';input.checked=on;input.setAttribute('role','switch');input.setAttribute('aria-label',r.querySelector('strong').textContent);
  input.onchange=()=>fn(input.checked);r.append(input);
 }
 function arrows(r,i,list,fn){
  for(const by of [-1,1]){
   const b=button(r,by<0?'↑':'↓',()=>fn(move(list,i,by)),'circle');
   b.disabled=i+by<0||i+by>=list.length;b.setAttribute('aria-label',(by<0?'Subir ':'Descer ')+r.querySelector('strong').textContent);
  }
 }
 function select(label,key,options){
  const r=row(label),el=document.createElement('select');el.setAttribute('aria-label',label);
  for(const [value,name] of options)el.add(new Option(name,value,false,value===pref[key]));
  el.onchange=()=>{pref[key]=options[el.selectedIndex][0];commit();show()};r.append(el);
 }
 function title(t){const el=document.createElement('h3');el.textContent=t;$('#prefContent').append(el)}
 function sources(){
  title('Fontes e extensões');
  button(row('Extensões web','Repositórios, JSON, APK, JAR e proxy CORS'),'Gerenciar',()=>extensions.manager());
  button(row('Stremio','Catálogos e reprodução por manifesto'),'Gerenciar',sourceManager);
  button(row('Pesquisa nas fontes'),'Buscar',directSearch);
  for(const [label,list,store] of [['Extensões instaladas',extensions.entries(),extensions.replace],['Manifestos Stremio',providers,replaceProviders]]){
   if(!list.length)continue;title(label);
   list.forEach((p,i)=>{
    const r=row(p.rule?.name||p.name,p.rule?types[p.rule.type.toUpperCase()]:new URL(p.root).hostname);
    arrows(r,i,list,next=>{store(next);show()});
    toggle(r,p.enabled!==false,on=>{store(list.map((x,n)=>i===n?{...x,enabled:on}:x));show()});
   });
  }
 }
 function discovery(){
  title('Ordem dos catálogos');
  pref.order.forEach((id,i)=>{
   const r=row(id,id==='IMDb'?'Filmes e séries via Cinemeta':'Animes e mangás');
   arrows(r,i,pref.order,next=>{pref.order=next;commit();show()});
   toggle(r,pref.catalogs.includes(id),on=>{pref.catalogs=on?[...pref.catalogs,id]:pref.catalogs.filter(x=>x!==id);commit()});
  });
  title('Personalização');
  toggle(row('Para você','Com base nos gêneros dos títulos em andamento e concluídos'),pref.recommended,v=>{pref.recommended=v;commit()});
  toggle(row('Catálogos Stremio','Consultar manifestos ativos ao abrir Explorar e pesquisar'),pref.addons,v=>{pref.addons=v;commit()});
  const r=row('Ocultar gêneros','Separe por vírgulas. Use os nomes exibidos no catálogo.');
  const field=document.createElement('input');field.placeholder='Horror, Drama';field.value=pref.exclude;field.setAttribute('aria-label','Gêneros ocultos');field.oninput=()=>{pref.exclude=field.value;commit()};r.append(field);
 }
 function appearance(){
  title('Aparência');
  select('Modo','mode',[['auto','Sistema'],['dark','Escuro'],['light','Claro']]);
  toggle(row('Capas compactas'),pref.compact,v=>{pref.compact=v;commit()});
  title('Tema');
  const box=document.createElement('div');box.className='palettes';$('#prefContent').append(box);
  for(const [id,pair] of Object.entries(palettes)){
   const label=id.toLowerCase().replaceAll('_',' ').replace(/\b\w/g,x=>x.toUpperCase()).replace('Rose Pine','Rosé Pine');
   const b=button(box,label,()=>{pref.theme=id;commit();show()},'palette');
   b.setAttribute('aria-pressed',pref.theme===id);
   const c=pair[+(document.documentElement.style.colorScheme==='light')];
   const sample=document.createElement('i');sample.style.background='linear-gradient(110deg,'+c[0]+' 35%,'+c[2]+' 35% 64%,'+c[5]+' 64%)';b.prepend(sample);
  }
 }
 function playback(){
  title('Reprodução e leitura');
  select('Velocidade do vídeo','speed',[.5,.75,1,1.25,1.5,1.75,2].map(n=>[n,n+'×']));
  select('Direção de leitura','direction',[[1,'Esquerda para direita'],[-1,'Direita para esquerda']]);
 }
 function local(){
  title('Dados locais');
  row('Biblioteca',items.length+' títulos · '+items.filter(t=>t.lastRead||t.updated).length+' no histórico');
  button(row('Arquivos neste navegador',items.filter(t=>t.fileCount).length+' títulos com mídia local'),'Abrir',()=>{location.hash='arquivos'});
  button(row('Backup da biblioteca',items.length+' títulos · arquivos de mídia ficam neste navegador'),'Gerenciar',backupDialog);
  button(row('Cache de catálogos','Mantém o histórico, as fontes e a biblioteca'),'Limpar',()=>{explore.clear();notify('Cache de catálogos limpo')});
  button(row('Licenças','Tsumugi Web · GNU GPL v3'),'Abrir',()=>window.open('./LICENSE.txt','_blank','noopener'));
  button(row('Restaurar preferências','Mantém fontes, arquivos e biblioteca'),'Restaurar',()=>{if(confirm('Restaurar aparência, leitura e filtros padrão?')){localStorage.removeItem(prefKey);location.reload()}});
 }
 const sections={sources:['Fontes',sources],explore:['Explorar',discovery],theme:['Aparência',appearance],player:['Reprodução e leitura',playback],local:['Dados e backup',local]};
 function show(){
  host.innerHTML='<h2>Configurações</h2><div class="prefGrid"><div id="prefMenu"></div><div id="prefContent"></div></div>';
  for(const [id,[label]] of Object.entries(sections)){
   const b=button($('#prefMenu'),label,()=>{section=id;show()},'prefTab');b.setAttribute('aria-pressed',id===section);
  }
  sections[section][1]();
 }
 let checking=false;
 async function checkUpdates(){
  if(checking)return;
  const queue=items.filter(t=>extensions.chapterSource(t));
  if(!queue.length){notify('Adicione títulos de uma extensão Web com capítulos ou episódios.');return}
  checking=true;let count=0,failures=0,first=0;
  const button=$('#checkNow');if(button)button.disabled=true;
  try{
   for(const t of queue){
    if(page!=='historico'||group!=='UPDATES')break;
    try{
     const ids=await extensions.chapterIds(t),key=['chapters',t.id];
     if(!items.includes(t))continue;
     const previous=await media(key),known=new Set(previous||ids);
     if(!previous)first++;
     const fresh=ids.filter(id=>!known.has(id)).length;
     await media(key,ids);
     if(fresh){count+=fresh;t.newUnits=(t.newUnits||0)+fresh;t.checkedAt=Date.now();save(items)}
    }catch{failures++}
   }
  }finally{
   checking=false;if(page==='historico')render();
   notify(count+' novas unidades · '+first+' primeiras verificações · '+failures+' falhas');
  }
 }
 function emptyUpdates(){
  if(page!=='historico'||group!=='UPDATES')return '';
  return shown.length?'':'<div class="empty">A primeira verificação registra os capítulos e episódios disponíveis. As próximas mostram o que chegou depois.</div>';
 }
 function organize(){
  const bar=$('#organize');bar.replaceChildren();bar.hidden=false;
  const choices=page==='biblioteca'?{ALL:'Tudo',...states,FILES:'Arquivos locais'}:page==='historico'?{ALL:'Histórico',UPDATES:'Atualizações',NEW:'Adicionados'}:null;
  if(choices)for(const [id,label] of Object.entries(choices)){
   const b=button(bar,label,()=>{group=id;render()},group===id?'on':'');b.setAttribute('aria-pressed',id===group);
  }else bar.hidden=true;
  if(page==='biblioteca'&&group!=='ALL')shown=shown.filter(t=>group==='FILES'?t.fileCount:t.status===group);
  if(page==='historico'&&group==='UPDATES'){
   shown=shown.filter(t=>t.newUnits);
   const check=button(bar,checking?'Verificando…':'Verificar agora',checkUpdates,'secondary');check.id='checkNow';check.disabled=checking;
  }
  if(page==='historico'&&group==='ALL')shown=shown.filter(t=>t.lastRead||t.updated);
  if(page==='arquivos')shown=shown.filter(t=>t.fileCount);
 }
 function cards(card){
  if(page==='arquivos')$('#title').textContent='Arquivos locais';
  if(page==='historico'&&$('#order').value==='recent')shown.sort((a,b)=>recentTime(b)-recentTime(a));
  if(page!=='inicio'||query.value)return shown.map(card).join('');
  const groups=[['Continuar assistindo',t=>t.status==='IN_PROGRESS'&&t.kind!=='MANGA'],['Continuar lendo',t=>t.status==='IN_PROGRESS'&&t.kind==='MANGA'],['Planejados',t=>t.status==='PLAN'],['Pausados',t=>t.status==='PAUSED'],['Concluídos',t=>t.status==='COMPLETED']];
  return groups.map(([title,test])=>{
   const html=shown.map((t,i)=>test(t)&&t.id!==$('#hero').dataset.id?card(t,i):'').join('');
   return html?'<section class="homeRow"><h3>'+title+'</h3><div class="rail">'+html+'</div></section>':'';
  }).join('')||($('#hero').children.length?'<span hidden></span>':'');
 }
 const recentTime=t=>group==='NEW'?t.added:group==='UPDATES'?t.checkedAt:(t.lastRead||t.updated);
 return {show,organize,cards,checkUpdates,emptyUpdates,discoverySettings(){section="explore";location.hash="configuracoes";if(page==="configuracoes")show()},recentTime,reset(){group='ALL'}};
})();
