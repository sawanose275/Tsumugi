const prefix='tsumugi:'+self.registration.scope;
const version=prefix+'v7';
const resources=['./','./index.html','./app.js','./server.js','./sources.js','./converter.js','./extensions.js','./repositories.js','./native-sources.js','./native-ui.js','./style.css','./vale.jpg','./capas.jpg','./icon.svg','./LICENSE.txt'];
self.addEventListener('install',e=>e.waitUntil(caches.open(version).then(c=>c.addAll(resources))));
self.addEventListener('activate',e=>e.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(k=>k.startsWith(prefix)&&k!==version).map(k=>caches.delete(k))))));
self.addEventListener('fetch',e=>{
 if(e.request.method!=='GET'||!resources.some(r=>new URL(r,self.registration.scope).href===e.request.url))return;
 e.respondWith(caches.open(version).then(async c=>(await c.match(e.request))||fetch(e.request)));
});
