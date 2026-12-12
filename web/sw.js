const SCOPE=new URL(self.registration.scope).pathname;
const CACHE='cloudbreak-shell-'+encodeURIComponent(SCOPE)+'-v3';
const FILES=['./','./index.html','./style.css','./app.js','./language.js','./weather.js','./storage.js','./icons.js','./radar.js','./radar-worker.js','./manifest.webmanifest','./assets/icon.svg'];
self.addEventListener('install',event=>event.waitUntil(caches.open(CACHE).then(c=>c.addAll(FILES)).then(()=>self.skipWaiting())));
self.addEventListener('activate',event=>event.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(k=>k.startsWith('cloudbreak-shell-'+encodeURIComponent(SCOPE)+'-')&&k!==CACHE).map(k=>caches.delete(k)))).then(()=>self.clients.claim())));
self.addEventListener('fetch',event=>{
 const u=new URL(event.request.url);
 if(event.request.method!=='GET'||u.origin!==self.location.origin||!u.pathname.startsWith(SCOPE))return;
 // This worker only owns this project's shell. External provider requests use normal browser HTTP caching.
 if(!FILES.some(f=>new URL(f,self.registration.scope).pathname===u.pathname))return;
 event.respondWith(fetch(event.request).then(r=>{if(r.ok){const copy=r.clone();event.waitUntil(caches.open(CACHE).then(c=>c.put(event.request,copy)));}return r;}).catch(async()=>await caches.match(event.request)||Response.error()));
});
