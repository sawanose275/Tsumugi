'use strict';
const explore=(()=>{
 const services=[
  ['MOVIE','Filmes','IMDb',cinema],['SERIES','Séries','IMDb',cinema],
  ['ANIME','Animes','AniList',ani],['MANGA','Mangás','AniList',ani],
  ['ANIME','Animes','MyAnimeList',mal],['MANGA','Mangás','MyAnimeList',mal]
 ];
 const cache=new Map();
 let category='ALL',version=0,delay,last='',focusIndex=0;
 const text=x=>String(x||'').replace(/<[^>]*>/g,' ').replace(/\s+/g,' ').trim();
 function entry(item,source,score,link,genres){
  item.genres=Array.isArray(genres)?genres:[];return {item,source,score:parseFloat(score)||0,link,genres:item.genres.slice(0,2).join(' · ')};
 }
 const excludedCinema=new Set(['Short','Documentary','Talk-Show','News','Reality-TV','Game-Show','Music']);
 function cinemaAllowed(kind,m,feed,genre){
  const genres=[m.genres||m.genre||[]].flat(),score=parseFloat(m.imdbRating);
  const min=feed==='year'?5.8:feed==='imdbRating'?7.4:genre?6.5:6.8;
  if(Number.isFinite(score)?score<min:feed!=='year')return false;
  return !genres.some(g=>excludedCinema.has(g))&&!(kind==='SERIES'&&genre!=='Animation'&&genres.includes('Animation'));
 }
 async function cinema(kind,q,feed='top',genre=''){
  const type=kind.toLowerCase();
  const result=await directJSON('https://v3-cinemeta.strem.io/catalog/'+type+'/'+feed+(q?'/search='+encodeURIComponent(q):genre?'/genre='+encodeURIComponent(genre):'')+'.json');
  const rows=result.metas.filter(m=>/^tt\d+$/.test(m.imdb_id||m.id)&&m.name&&m.poster&&(q||cinemaAllowed(kind,m,feed,genre)));
  if(feed==='imdbRating')rows.sort((a,b)=>parseFloat(b.imdbRating)-parseFloat(a.imdbRating));
  return rows.slice(0,40).map(m=>{
   const id=m.imdb_id||m.id;
   return entry(listing(id,m.name,kind,m.year||m.releaseInfo,m.poster,m.description,m.background),'IMDb',m.imdbRating,'https://www.imdb.com/title/'+id+'/',m.genres||m.genre);
  });
 }
 async function ani(kind,q,ranking=false,custom=''){
  const format=kind==='MANGA'?'countryOfOrigin:"JP",format:MANGA,popularity_greater:12000,averageScore_greater:72':'popularity_greater:20000';
  const selection=q?'sort:SEARCH_MATCH':'genre_not_in:["Ecchi","Hentai"],'+(custom||format+',sort:'+(ranking?'POPULARITY_DESC':'TRENDING_DESC'));
  const query='query($kind: MediaType!, $q: String){Page(perPage: 24){media(type:$kind,search:$q,isAdult:false,'+selection+'){id idMal title{romaji english} startDate{year} coverImage{large} bannerImage description averageScore genres}}}';
  const r=await directJSON('https://graphql.anilist.co',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({query,variables:{kind,q:q||null}})});
  return r.data.Page.media.map(m=>({...entry(listing('anilist:'+kind+':'+m.id,m.title.romaji||m.title.english,kind,m.startDate?.year,m.coverImage.large,text(m.description),m.bannerImage),'AniList',m.averageScore/10,'https://anilist.co/'+kind.toLowerCase()+'/'+m.id,m.genres),malId:m.idMal,altLink:m.idMal?'https://myanimelist.net/'+kind.toLowerCase()+'/'+m.idMal:''}));
 }
 async function mal(kind,q){
  const type=kind.toLowerCase();
  try{
  const r=await directJSON('https://api.jikan.moe/v4/'+(q?type+'?q='+encodeURIComponent(q):'top/'+type+'?filter=bypopularity')+'&sfw=true&limit=20'+(kind==='MANGA'&&!q?'&type=manga':''),{signal:AbortSignal.timeout(6000)});
  return r.data.map(m=>entry(listing('mal:'+type+':'+m.mal_id,m.title,kind,m.year||m.published?.from,m.images?.jpg?.large_image_url,m.synopsis),'MyAnimeList',m.score,'https://myanimelist.net/'+type+'/'+m.mal_id,m.genres?.map(g=>g.name)));
  }catch(e){
   if(!pref.catalogs.includes('AniList'))throw e;
   if(q){const results=await fetchRow(services.find(x=>x[0]===kind&&x[2]==='AniList'),q);if(results.length)return [];throw e}
   const rows=await ani(kind,q,true);
   return rows.filter(x=>x.malId).map(x=>({...x,altLink:'https://myanimelist.net/'+type+'/'+x.malId}));
  }
 }
 function fetchRow([kind,,source,load,uid],q){
  const key=JSON.stringify([kind,source,uid,q,pref.catalogs]);
  const old=cache.get(key);
  if(old&&old.expires>Date.now())return old.promise;
  const promise=load(kind,q).catch(e=>{cache.delete(key);throw e});
  cache.set(key,{expires:Date.now()+600000,promise});
  if(cache.size>40)cache.delete(cache.keys().next().value);
  return promise;
 }
 function inspect({item:t,link,source,score,genres,altLink}){
  const saved=items.find(x=>x.id===t.id);if(saved)return details(saved);
  openDialog(head('Detalhes')+'<div class="row detail">'+poster(t)+'<div><h2>'+esc(t.title)+'</h2><p class="muted">'+esc([types[t.kind],t.year,genres,score?'★ '+score:''].filter(Boolean).join(' · '))+'</p></div></div><p>'+esc(t.description)+'</p><button class="primary" id="addFound">'+icon('plus')+'Adicionar à biblioteca</button><a class="secondary" target="_blank" rel="noopener noreferrer" href="'+esc(link)+'">Ver no '+source+'</a>');
  if(!link)panel.querySelector('a.secondary')?.remove();
  if(altLink){
   const alt=document.createElement('a');alt.href=altLink;alt.className='secondary';alt.target='_blank';alt.rel='noopener noreferrer';alt.textContent='Ver no MyAnimeList';panel.append(alt);
  }
  const find=document.createElement('button');find.className='secondary';find.textContent='Buscar nas minhas fontes';
  find.onclick=()=>{directSearch();const input=panel.querySelector('[name=term]');if(input)input.value=t.title};panel.append(find);
  $('#addFound').onclick=()=>{
   try{if(!items.some(x=>x.id===t.id))save([{...t,added:Date.now()},...items]);panel.close();notify('Título adicionado à biblioteca')}
   catch{notify('Não foi possível salvar o título.')}
  };
 }
 function feature(list){
  const box=$('#featured');
  if(!list.length){box.replaceChildren();return}
  focusIndex=(focusIndex+list.length)%list.length;
  const row=list[focusIndex],t=row.item;
  box.innerHTML='<img class="panorama" alt="" fetchpriority="high"><div class="featureBody"><div class="eyebrow">Em destaque</div><h1>'+esc(t.title)+'</h1><div class="row meta">'+esc([types[t.kind],t.year,row.genres].filter(Boolean).join(' · '))+(row.score?'<span>★ '+row.score+' · '+row.source+'</span>':'')+'</div><p class="blurb">'+esc(t.description)+'</p><button class="primary">'+icon('info')+'Ver detalhes</button></div><div class="row arrows"><button aria-label="Anterior">'+icon('left')+'</button><button aria-label="Próximo">'+icon('right')+'</button></div>';
  const img=box.querySelector('img');img.onerror=()=>{img.onerror=null;img.src=t.cover};img.src=t.backdrop||t.cover;
  box.querySelector('.primary').onclick=()=>inspect(row);
  box.querySelectorAll('.arrows button').forEach((b,i)=>b.onclick=()=>{focusIndex+=i?1:-1;feature(list)});
 }
 function shelf(section,rows){
  const rail=section.querySelector('.rail');
  rail.replaceChildren();
  if(!rows.length){rail.textContent='Nenhum resultado.';return}
  for(const row of rows){
   const t=row.item,b=document.createElement('button');b.className='card';
   b.innerHTML=poster(t)+'<strong>'+esc(t.title)+'</strong><em>'+esc([t.year,row.score?'★ '+row.score:''].filter(Boolean).join(' · '))+'</em>';
   b.onclick=()=>inspect(row);rail.append(b);
  }
  section.querySelectorAll('.turn').forEach((b,i)=>b.onclick=()=>rail.scrollBy({left:(i?1:-1)*rail.clientWidth*.9,behavior:matchMedia('(prefers-reduced-motion: reduce)').matches?'instant':'smooth'}));
 }
 function extraFeeds(kind){
  if(['MOVIE','SERIES'].includes(kind)&&pref.catalogs.includes('IMDb')){
   const movie=kind==='MOVIE';
   return [['Mais bem avaliados','imdbRating'],['Lançamentos','year'],['Ficção científica','top','Sci-Fi'],movie?['Suspense e crime','top','Thriller']:['Crime','top','Crime'],['Comédia','top','Comedy'],movie?['Terror e mistério','top','Horror']:['Mistério','top','Mystery']].map(([label,feed,genre])=>[kind,label,'IMDb',()=>cinema(kind,'',feed,genre),feed+':'+(genre||'')]);
  }
  if(!pref.catalogs.includes('AniList'))return [];
  const now=new Date(),season=['WINTER','SPRING','SUMMER','FALL'][Math.floor(now.getMonth()/3)];
  const feeds=kind==='ANIME'?[
   ['Nesta temporada','sort:[POPULARITY_DESC,SCORE_DESC],season:'+season+',seasonYear:'+now.getFullYear()+',format:TV'],
   ['Mais bem avaliados','sort:[SCORE_DESC,POPULARITY_DESC],format:TV,popularity_greater:80000,averageScore_greater:78'],
   ['Filmes de anime','sort:[FAVOURITES_DESC,SCORE_DESC],format:MOVIE,popularity_greater:35000,averageScore_greater:74']
  ]:kind==='MANGA'?[
   ['Mais bem avaliados','countryOfOrigin:"JP",format:MANGA,sort:[SCORE_DESC,POPULARITY_DESC],popularity_greater:30000,averageScore_greater:78'],
   ['Em publicação','countryOfOrigin:"JP",format:MANGA,status:RELEASING,sort:POPULARITY_DESC,popularity_greater:12000,averageScore_greater:72']
  ]:[];
  return feeds.map(([label,args])=>[kind,label,'AniList',()=>ani(kind,'',false,args),args]);
 }
 function servicesForPage(){
  const all=pref.order.filter(id=>pref.catalogs.includes(id)).flatMap(id=>services.filter(s=>s[2]===id));
  if(pref.addons)providers.forEach((p,i)=>{
   if(p.enabled===false)return;
   p.catalogs.forEach((c,j)=>{
    const kind=({movie:'MOVIE',series:'SERIES',anime:'ANIME'})[c.type];
    if(kind)all.push([kind,c.name,p.name,async(_,q)=>(await lookup('addon:'+i+':'+j,q)).map(t=>entry(t,p.name,0,'',[])),JSON.stringify([p.root,c.id,c.type])]);
   });
  });
  return all;
 }
 const fold=s=>String(s||'').normalize('NFD').replace(/\p{M}/gu,'').toLowerCase().trim();
 function root(title){
  const clean=fold(title);
  return clean.split(':')[0].replace(/\([^)]*\)/g,' ').replace(/\b(?:(?:season|part|temporada|parte)\s*\d+|the final|\d+(?:st|nd|rd|th)\s+season).*$/,'').replace(/[^\p{L}\p{N}]+/gu,' ').trim()||clean;
 }
 function plan(groups,q,library){
  const owned=new Set(library.flatMap(t=>[t.id,root(t.title)])),seen=new Set();
  const blocked=new Set(pref.exclude.split(',').map(fold).filter(Boolean));
  const interests=new Map();
  for(const t of library)if(t.status==='IN_PROGRESS'||t.status==='COMPLETED')
   for(const g of t.genres||[])interests.set(fold(g),(interests.get(fold(g))||0)+1);
  const keys=r=>[r.item.id,...(r.malId?['mal:'+r.item.kind.toLowerCase()+':'+r.malId]:[]),q?r.item.kind+'|'+fold(r.item.title)+'|'+r.item.year:root(r.item.title)];
  const saved=r=>owned.has(r.item.id)||owned.has(root(r.item.title));
  const eligible=r=>r.item.title&&!(r.item.genres||[]).some(g=>blocked.has(fold(g)))&&(q||r.item.cover&&!/^(?:sem título|untitled|unknown|tba)$/i.test(r.item.title)&&!(r.item.genres||[]).some(g=>/^(ecchi|hentai)$/i.test(g)));
  const pools=groups.map(rows=>rows?.filter(eligible).sort((a,b)=>q?0:Number(saved(a))-Number(saved(b))));
  function take(rows,limit,min){
   const local=new Set(),out=[];
   for(const r of rows){
    const ids=keys(r);if(ids.some(k=>seen.has(k)||local.has(k)))continue;
    ids.forEach(k=>local.add(k));out.push(r);if(out.length===limit)break;
   }
   if(out.length<min)return [];
   local.forEach(k=>seen.add(k));return out;
  }
  const flat=pools.flatMap(x=>x||[]);
  const heroes=q?[]:take(flat.filter(r=>r.item.backdrop&&!saved(r)),Math.min(5,Math.max(0,flat.length-3)),1);
  let personal=[];
  if(!q&&pref.recommended&&interests.size){
   const affinity=r=>(r.item.genres||[]).reduce((n,g)=>n+(interests.get(fold(g))||0),0);
   personal=take(flat.filter(r=>!saved(r)&&affinity(r)>0).sort((a,b)=>affinity(b)-affinity(a)||b.score-a.score),10,3);
  }
  return {heroes,personal,rows:pools.map(pool=>pool&&take(pool,q?36:16,q?1:3))};
 }
 let refreshTime=0;
 function render(){
  clearTimeout(delay);if(page!=='explorar')return;
  const q=query.value.trim().slice(0,160),all=servicesForPage();
  const key=JSON.stringify([q,category,pref,all.map(s=>s[4]),items.map(t=>[t.id,t.title,t.status])]);
  if(last===key&&Date.now()-refreshTime<600000)return;
  last=key;refreshTime=Date.now();const token=++version;focusIndex=0;
  $('#categories').innerHTML=['ALL',...Object.keys(types)].map((k,i)=>'<button data-cat="'+k+'" aria-pressed="'+(category===k)+'" class="'+(category===k?'on':'')+'">'+names[i]+'</button>').join('');
  const host=$('#shelves');host.replaceChildren();feature([]);
  const selected=all.filter(([k])=>category==='ALL'||k===category);
  if(!q)selected.push(...extraFeeds(category));
  const loaded=selected.map(()=>null),errors=new Set();
  function makeSection(label,source){
   const section=document.createElement('section');host.append(section);
   section.innerHTML='<div class="row"><h3>'+esc(label)+'</h3><span class="provider">'+esc(source)+'</span><button class="circle turn" aria-label="Voltar">'+icon('left')+'</button><button class="circle turn" aria-label="Avançar">'+icon('right')+'</button></div><div class="rail" aria-live="polite"></div>';
   section.querySelector('.rail').innerHTML='<div class="skeleton" aria-label="Carregando"></div>'.repeat(6);
   return section;
  }
  const personal=makeSection('Para você','');personal.hidden=true;
  const sections=selected.map(([,name,source,,uid])=>makeSection(name+(q||uid?'':source==='AniList'?' em alta':' populares'),source));
  const status=document.createElement('p');status.className='empty';status.hidden=true;host.append(status);
  let featuredKey='';
  function updateSection(el,rows){
   el.hidden=!rows.length;
   const signature=JSON.stringify(rows.map(r=>r.item.id));
   if(el.dataset.signature!==signature){el.dataset.signature=signature;shelf(el,rows)}
  }
  function draw(){
   const {heroes,personal:rec,rows}=plan(loaded,q,items);
   const ids=heroes.map(x=>x.item.id).join('|');
   if(ids!==featuredKey){featuredKey=ids;feature(heroes)}
   updateSection(personal,rec);
   rows.forEach((group,i)=>{if(group&&!errors.has(i))updateSection(sections[i],group)});
   status.hidden=!!(heroes.length||rec.length||errors.size||rows.some(group=>!group||group.length));
   if(!status.hidden){
    status.textContent=!selected.length?'Nenhum catálogo ativo nesta categoria.':q?'Nenhum resultado para essa busca.':'Nenhum título disponível com estes filtros.';
    const b=document.createElement('button');b.className='secondary';b.textContent='Configurar Explorar';b.onclick=preferences.discoverySettings;status.append(b);
   }
  }
  if(!selected.length)draw();
  selected.forEach((service,i)=>{
   const section=sections[i],rail=section.querySelector('.rail');
   async function refresh(){
    try{
     const rows=await fetchRow(service,q);if(token!==version)return;
     errors.delete(i);loaded[i]=rows;
     if(service[2]==='MyAnimeList'&&rows[0]?.altLink&&rows[0].source==='AniList'){
      section.querySelector('.provider').textContent='AniList';
      section.querySelector('h3').textContent=service[1]+' mais populares';
     }
     draw();
    }catch(e){
     if(token!==version)return;
     errors.add(i);loaded[i]=[];rail.textContent=directError(e);
     const retry=document.createElement('button');retry.className='secondary';retry.textContent='Tentar novamente';
     retry.onclick=()=>{rail.textContent='Carregando…';refresh()};rail.append(retry);draw();
    }
   }
   refresh();
  });
 }
 $('#categories').onclick=e=>{if(e.target.dataset.cat){category=e.target.dataset.cat;render()}};
 $('#catalogs').onclick=()=>{
  openDialog(head('Catálogos')+'<div id="catalogMenu"></div><button id="configureExplore" class="secondary">Organizar catálogos</button><button id="customSources" class="secondary">Fontes e extensões</button>');
  servicesForPage().forEach(([kind,name,source],index)=>{
   const b=document.createElement('button');b.className='secondary';b.textContent=name+' · '+source+(source==='IMDb'?' via Cinemeta':'');
   b.onclick=()=>{panel.close();category='ALL';query.value='';render();const section=$('#shelves').children[index+1];if(section.hidden)notify('Nenhum título novo nessa lista.');else section.scrollIntoView({block:'start'})};
   $('#catalogMenu').append(b);
  });
  $('#configureExplore').onclick=()=>{panel.close();preferences.discoverySettings()};
  $('#customSources').onclick=directSearch;
 };
 return {render,plan,cinemaAllowed,clear(){cache.clear();last='';version++},schedule(){clearTimeout(delay);delay=setTimeout(render,500)}};
})();
