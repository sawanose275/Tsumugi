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
  return {item,source,score:parseFloat(score)||0,link,genres:(genres||[]).slice(0,2).join(' · ')};
 }
 async function cinema(kind,q){
  const type=kind.toLowerCase();
  const result=await directJSON('https://v3-cinemeta.strem.io/catalog/'+type+'/top'+(q?'/search='+encodeURIComponent(q):'')+'.json');
  return result.metas.filter(m=>/^tt\d+$/.test(m.imdb_id||m.id)&&m.name&&m.poster).slice(0,36).map(m=>{
   const id=m.imdb_id||m.id;
   return entry(listing(id,m.name,kind,m.year||m.releaseInfo,m.poster,m.description,m.background),'IMDb',m.imdbRating,'https://www.imdb.com/title/'+id+'/',m.genres||m.genre);
  });
 }
 async function ani(kind,q,ranking=false){
  const query='query($kind: MediaType!, $q: String){Page(perPage: 24){media(type:$kind,search:$q,isAdult:false,sort:'+(q?'SEARCH_MATCH':ranking?'POPULARITY_DESC':'TRENDING_DESC')+'){id idMal title{romaji english} startDate{year} coverImage{large} bannerImage description averageScore genres}}}';
  const r=await directJSON('https://graphql.anilist.co',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({query,variables:{kind,q:q||null}})});
  return r.data.Page.media.map(m=>({...entry(listing('anilist:'+kind+':'+m.id,m.title.romaji||m.title.english,kind,m.startDate?.year,m.coverImage.large,text(m.description),m.bannerImage),'AniList',m.averageScore/10,'https://anilist.co/'+kind.toLowerCase()+'/'+m.id,m.genres),malId:m.idMal,altLink:m.idMal?'https://myanimelist.net/'+kind.toLowerCase()+'/'+m.idMal:''}));
 }
 async function mal(kind,q){
  const type=kind.toLowerCase();
  try{
  const r=await directJSON('https://api.jikan.moe/v4/'+(q?type+'?q='+encodeURIComponent(q):'top/'+type+'?filter=bypopularity')+'&sfw=true&limit=20',{signal:AbortSignal.timeout(6000)});
  return r.data.map(m=>entry(listing('mal:'+type+':'+m.mal_id,m.title,kind,m.year||m.published?.from,m.images?.jpg?.large_image_url,m.synopsis),'MyAnimeList',m.score,'https://myanimelist.net/'+type+'/'+m.mal_id,m.genres?.map(g=>g.name)));
  }catch(e){
   if(q){const results=await fetchRow(services.find(x=>x[0]===kind&&x[2]==='AniList'),q);if(results.length)return [];throw e}
   const rows=await ani(kind,q,true);
   return rows.filter(x=>x.malId).map(x=>({...x,altLink:'https://myanimelist.net/'+type+'/'+x.malId}));
  }
 }
 function fetchRow([kind,,source,load],q){
  const key=JSON.stringify([kind,source,q]);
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
  if(altLink){
   const alt=document.createElement('a');alt.href=altLink;alt.className='secondary';alt.target='_blank';alt.rel='noopener noreferrer';alt.textContent='Ver no MyAnimeList';panel.append(alt);
  }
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
 function render(){
  clearTimeout(delay);
  if(page!=='explorar')return;
  const q=query.value.trim().slice(0,160),key=JSON.stringify([q,category]);
  if(last===key)return;
  last=key;const token=++version;focusIndex=0;
  $('#categories').innerHTML=['ALL',...Object.keys(types)].map((k,i)=>'<button data-cat="'+k+'" aria-pressed="'+(category===k)+'" class="'+(category===k?'on':'')+'">'+names[i]+'</button>').join('');
  const root=$('#shelves');root.replaceChildren();feature([]);
  const selected=services.filter(([k])=>category==='ALL'||k===category);
  const loaded=[];
  selected.forEach((service,i)=>{
   const [,name,source]=service,section=document.createElement('section');root.append(section);
   section.innerHTML='<div class="row"><h3>'+name+(q?'':' populares')+'</h3><span class="provider">'+source+'</span><button class="circle turn" aria-label="Voltar em '+name+'">'+icon('left')+'</button><button class="circle turn" aria-label="Avançar em '+name+'">'+icon('right')+'</button></div><div class="rail" aria-live="polite"></div>';
   const rail=section.querySelector('.rail');rail.innerHTML='<div class="skeleton" aria-label="Carregando"></div>'.repeat(7);
   async function refresh(){
    try{
     const rows=await fetchRow(service,q);
     if(token!==version)return;
     if(source==='MyAnimeList'&&rows[0]?.altLink){
      section.querySelector('.provider').textContent='AniList';
      section.querySelector('h3').textContent=name+' mais populares';
     }else if(source==='AniList'&&!q)section.querySelector('h3').textContent=name+' em alta';
     if(q&&source==='MyAnimeList'&&!rows.length){section.hidden=true}else shelf(section,rows);loaded[i]=rows;
     if(!q&&!$('#featured').children.length){
      const first=loaded.find(a=>a?.length);
      if(first&&(i===0||loaded[0]))feature(first.filter(x=>x.item.backdrop).slice(0,5));
     }
    }catch(e){
     if(token!==version)return;
     loaded[i]=[];rail.textContent=directError(e);
     const retry=document.createElement('button');retry.className='secondary';retry.textContent='Tentar novamente';
     retry.onclick=()=>{rail.textContent='Carregando…';refresh()};rail.append(retry);
     if(!q&&!$('#featured').children.length)feature((loaded.find(a=>a?.length)||[]).filter(x=>x.item.backdrop).slice(0,5));
    }
   }
   refresh();
  });
 }
 $('#categories').onclick=e=>{if(e.target.dataset.cat){category=e.target.dataset.cat;render()}};
 $('#catalogs').onclick=()=>{
  openDialog(head('Catálogos')+'<div id="catalogMenu"></div><button id="customSources" class="secondary">Fontes e extensões</button>');
  services.forEach(([kind,name,source],index)=>{
   const b=document.createElement('button');b.className='secondary';b.textContent=name+' · '+source+(source==='IMDb'?' via Cinemeta':'');
   b.onclick=()=>{panel.close();category='ALL';query.value='';render();$('#shelves').children[index].scrollIntoView({block:'start'})};
   $('#catalogMenu').append(b);
  });
  $('#customSources').onclick=directSearch;
 };
 return {render,schedule(){clearTimeout(delay);delay=setTimeout(render,500)}};
})();
