import { RADAR_BASE,radarPixel,parseRadar,parseNowcast,nowSeconds,time,stamp,pointKey,value,finite } from './weather.js';
import {fetchJSON} from './storage.js';
import {icon} from './icons.js';
const $=id=>document.getElementById(id);
const CACHE='cloudbreak.web.radar.v1.'+encodeURIComponent(new URL('./',import.meta.url).pathname);
const cities=[{name:'Uppsala',lat:59.8586,lon:17.6389},{name:'Stockholm',lat:59.3293,lon:18.0686},{name:'Västerås',lat:59.6099,lon:16.5448},{name:'Gävle',lat:60.6749,lon:17.1413},{name:'Norrtälje',lat:59.758,lon:18.704},{name:'Örebro',lat:59.2753,lon:15.2134},{name:'Nyköping',lat:58.753,lon:17.0085},{name:'Falun',lat:60.6066,lon:15.6355}];
let worker;
try{worker=new Worker(new URL('./radar-worker.js',import.meta.url),{type:'module'});}catch{}
const pending=new Map();let sequence=0;
if(worker){worker.onmessage=({data})=>{const task=pending.get(data.id);if(!task){data.bitmap?.close();return;}pending.delete(data.id);clearTimeout(task.timer);data.error?task.reject(new Error(data.error)):task.resolve(data.bitmap);};worker.onerror=()=>{for(const t of pending.values()){clearTimeout(t.timer);t.reject(new Error('Radar image processing failed'));}pending.clear();};}
async function decode(blob){
 if(!worker||typeof OffscreenCanvas==='undefined')throw new Error('This browser cannot process the radar images. Use a current browser; the forecast remains available.');
 return new Promise((resolve,reject)=>{const id=++sequence;const timer=setTimeout(()=>{pending.delete(id);reject(new Error('Radar image processing timed out'));},15000);pending.set(id,{resolve,reject,timer});worker.postMessage({id,blob});});
}
async function png(url,signal){
 let cache,hit;try{cache=await caches.open(CACHE);hit=await cache.match(url);}catch{}
 if(hit)return hit.blob();
 const r=await fetch(url,{signal,credentials:'omit',cache:'force-cache'});if(!r.ok)throw new Error(`Radar image HTTP ${r.status}`);
 const blob=await r.blob();if(blob.size>4_000_000||!blob.type.includes('image/png'))throw new Error('Unexpected radar image');
 if(cache)try{await cache.put(url,new Response(blob,{headers:{'Content-Type':'image/png'}}));const keys=await cache.keys();for(const k of keys.slice(0,Math.max(0,keys.length-24)))await cache.delete(k);}catch{}
 return blob;
}
export class Radar {
 constructor(onUpdate){this.frames=[];this.index=0;this.point=null;this.active=false;this.onUpdate=onUpdate;this.updated=0;this.loading=false;this.nowcast=null;this.nowcastError=null;
  $('radar-play').onclick=()=>this.toggle();$('radar-latest').onclick=()=>{this.pause();this.index=this.frames.length-1;this.draw();};
  $('radar-range').oninput=e=>{this.pause();this.index=+e.target.value;this.draw();};
  this.observer=new ResizeObserver(()=>this.draw());this.observer.observe($('radar-map'));
 }
 setPoint(p){if(this.point&&pointKey(p)===pointKey(this.point)){this.point=p;this.draw();return;}this.cancel();for(const f of this.frames)f.bitmap.close();this.frames=[];this.index=0;this.point=p;this.updated=0;this.nowcast=null;this.nowcastError=null;this.draw();if(this.active)this.load();}
 show(active){this.active=active;if(!active)this.cancel();else{this.draw();this.load();}}
 cancel(){this.pause();this.controller?.abort();this.controller=null;this.loading=false;}
 pause(){clearInterval(this.timer);this.timer=null;$('radar-play').innerHTML=icon('play');$('radar-play').setAttribute('aria-label','Play radar observations');}
 toggle(){if(this.timer){this.pause();return;}if(this.frames.length<2)return;$('radar-play').innerHTML=icon('pause');$('radar-play').setAttribute('aria-label','Pause radar observations');this.timer=setInterval(()=>{if(!this.active||document.hidden){this.pause();return;}this.index=(this.index+1)%this.frames.length;this.draw();},750);}
 async load(){
  if(!this.point||this.loading||!this.active||document.hidden)return;
  const pos=radarPixel(this.point);
  if(pos.x<0||pos.y<0||pos.x>=471||pos.y>=887){this.error('This place is outside the Swedish radar image.');this.renderNowcast('Point nowcast is limited to the Nordic region.');return;}
  if(nowSeconds()-this.updated<300){this.draw();return;}
  this.loading=true;this.updated=nowSeconds();const controller=new AbortController();this.controller=controller;const key=pointKey(this.point);
  if(!this.frames.length){$('radar-empty').hidden=false;$('radar-empty').textContent='Loading radar observations…';}
  this.loadNowcast(controller.signal);
  try{
   const now=nowSeconds(),dates=[new Date(now*1000),new Date((now-5400)*1000)].map(d=>d.toISOString().slice(0,10).replaceAll('-','/'));
   const listings=await Promise.allSettled([...new Set(dates)].map(date=>fetchJSON(`${RADAR_BASE}/${date}.json`,{ttl:300,validate:parseRadar,signal:controller.signal})));
   if(controller.signal.aborted)return;
   const candidates=listings.flatMap(r=>r.status==='fulfilled'?r.value.data:[]).filter(f=>f.t>=now-5400&&f.t<=now+60).filter((f,i,a)=>a.findIndex(v=>v.t===f.t)===i).sort((a,b)=>a.t-b.t).slice(-19);
   if(!candidates.length)throw new Error('No recent SMHI radar observations are available');
   let failures=0;
   for(const f of candidates.toReversed()){
    if(controller.signal.aborted||key!==pointKey(this.point))return;
    if(this.frames.some(v=>v.t===f.t))continue;
    try{
     const blob=await png(f.url,controller.signal);const bitmap=await decode(blob);
     if(controller.signal.aborted||key!==pointKey(this.point)){bitmap.close();return;}
     this.frames.push({...f,bitmap,fetched:nowSeconds()});this.frames.sort((a,b)=>a.t-b.t);this.index=this.frames.length-1;this.draw();
    }catch(e){if(controller.signal.aborted)return;failures++;}
   }
   for(const f of this.frames.filter(f=>f.t<now-5400))f.bitmap.close();this.frames=this.frames.filter(f=>f.t>=now-5400);this.index=this.frames.length-1;
   if(!this.frames.length)throw new Error('Radar images could not be loaded or decoded. Retry after checking your connection.');
   this.warning=failures?'Some observations are missing; time gaps are retained.':null;this.draw();
  }catch(e){if(!controller.signal.aborted)this.error(e.message);}
  finally{if(this.controller===controller){this.loading=false;this.onUpdate?.();}}
 }
 error(message){this.warning=message;const el=$('radar-notice');el.textContent=message;el.hidden=false;if(!this.frames.length){$('radar-empty').textContent=message;$('radar-empty').hidden=false;}$('radar-play').disabled=this.frames.length<2;}
 async loadNowcast(signal){
  const p=this.point,key=pointKey(p);this.renderNowcast('Loading point nowcast…');
  const url=`https://api.met.no/weatherapi/nowcast/2.0/complete?lat=${p.lat.toFixed(4)}&lon=${p.lon.toFixed(4)}`;
  try{const r=await fetchJSON(url,{ttl:300,validate:parseNowcast,signal});if(signal.aborted||key!==pointKey(this.point))return;this.nowcast=r.data;this.nowcastError=null;this.renderNowcast();}
  catch(e){if(signal.aborted)return;this.nowcastError=e.message;this.renderNowcast('Point nowcast unavailable. Forecast and radar remain usable.');}
  this.onUpdate?.();
 }
 renderNowcast(message){
  const el=$('nowcast');el.replaceChildren();const h=document.createElement('h2');h.textContent='MET Norway · point rate, mm/h';el.append(h);
  const f=this.nowcast,now=nowSeconds();
  if(!message&&f&&(f.coverage!=='ok'||now-f.updated<0||now-f.updated>900||now-f.fetched>900))message=f.coverage!=='ok'?'Point nowcast has no usable radar coverage.':'Point nowcast is old; no fresh rates are shown.';
  const samples=f?.samples.filter(s=>s.t>=now-300&&s.t<=now+7200)||[];
  if(!message&&!samples.length)message='No upcoming point-rate samples available.';
  if(message){const p=document.createElement('p');p.textContent=message;el.append(p);return;}
  const strip=document.createElement('div');strip.className='rate-strip';
  for(const s of samples.filter((s,i)=>i%3===0)) {const v=document.createElement('div');v.className='rate';v.innerHTML=`<small>${time(s.t)}</small><span>${value(s.rate)}</span>`;strip.append(v);}el.append(strip);
 }
 draw(){
  if(!this.active)return;
  $('radar-play').disabled=this.frames.length<2;$('radar-range').disabled=this.frames.length<2;$('radar-latest').disabled=!this.frames.length;
  if(!this.frames.length)return;
  this.index=Math.max(0,Math.min(this.index,this.frames.length-1));const frame=this.frames[this.index];
  $('radar-empty').hidden=true;$('radar-range').max=this.frames.length-1;$('radar-range').value=this.index;$('radar-range').setAttribute('aria-valuetext',stamp(frame.t));
  $('radar-time').textContent=stamp(frame.t);$('radar-time').dateTime=new Date(frame.t*1000).toISOString();
  const old=nowSeconds()-this.frames.at(-1).t>900;
  $('radar-notice').textContent=old?'Old radar observations. See the observation time below.':this.warning||'';$('radar-notice').hidden=!old&&!this.warning;
  const canvas=$('radar-canvas'),rect=canvas.getBoundingClientRect();if(!rect.width||!rect.height)return;
  const dpr=Math.min(window.devicePixelRatio||1,2);canvas.width=Math.round(rect.width*dpr);canvas.height=Math.round(rect.height*dpr);const ctx=canvas.getContext('2d');ctx.scale(dpr,dpr);
  const w=rect.width,h=rect.height,p=radarPixel(this.point),span=150,scale=Math.min(w,h)/span;
  const left=Math.max(0,Math.min(321,p.x-75)),top=Math.max(0,Math.min(737,p.y-75));const ox=(w-span*scale)/2,oy=(h-span*scale)/2;
  ctx.fillStyle='#15232b';ctx.fillRect(0,0,w,h);ctx.strokeStyle='#263a46';ctx.lineWidth=1;
  for(let x=left-left%25;x<=left+span;x+=25){const px=ox+(x-left)*scale;ctx.beginPath();ctx.moveTo(px,0);ctx.lineTo(px,h);ctx.stroke();}
  for(let y=top-top%25;y<=top+span;y+=25){const py=oy+(y-top)*scale;ctx.beginPath();ctx.moveTo(0,py);ctx.lineTo(w,py);ctx.stroke();}
  ctx.imageSmoothingEnabled=true;ctx.imageSmoothingQuality='high';ctx.drawImage(frame.bitmap,left,top,span,span,ox,oy,span*scale,span*scale);
  ctx.font='12px system-ui';ctx.textBaseline='middle';
  const px=ox+(p.x-left)*scale,py=oy+(p.y-top)*scale;
  for(const city of cities){const q=radarPixel(city),x=ox+(q.x-left)*scale,y=oy+(q.y-top)*scale;if(x<20||y<28||x>w-75||y>h-30||Math.hypot(x-px,y-py)<28)continue;ctx.fillStyle='#d5e0e8';ctx.beginPath();ctx.arc(x,y,2,0,2*Math.PI);ctx.fill();ctx.strokeStyle='#15232b';ctx.lineWidth=4;ctx.strokeText(city.name,x+7,y);ctx.fillText(city.name,x+7,y);}
  ctx.strokeStyle='#b6f28a';ctx.lineWidth=2;ctx.beginPath();ctx.arc(px,py,7,0,2*Math.PI);ctx.stroke();ctx.beginPath();ctx.moveTo(px-12,py);ctx.lineTo(px+12,py);ctx.moveTo(px,py-12);ctx.lineTo(px,py+12);ctx.stroke();
  ctx.font='600 13px system-ui';ctx.textAlign='center';ctx.lineWidth=5;ctx.strokeStyle='#15232b';const labelX=Math.min(w-65,Math.max(65,px));ctx.strokeText(this.point.name,labelX,py+24,Math.max(100,w-24));ctx.fillStyle='#b6f28a';ctx.fillText(this.point.name,labelX,py+24,Math.max(100,w-24));
  ctx.textAlign='left';ctx.font='12px system-ui';ctx.fillStyle='#e7eff5';ctx.fillText('N ↑',18,22);ctx.fillStyle='#b8cbd7';ctx.fillText('Schematic · grid north',18,h-18);
  const bar=50000/2014.9581656*scale;ctx.strokeStyle='#f1f6fa';ctx.lineWidth=2;ctx.beginPath();ctx.moveTo(w-bar-18,h-24);ctx.lineTo(w-18,h-24);ctx.stroke();ctx.textAlign='right';ctx.fillText('50 km',w-18,h-38);
  canvas.setAttribute('aria-label',`SMHI radar observation ${stamp(frame.t)}. ${this.point.name} marked in green; north up, roughly 300 km regional view. Coverage is ambiguous; no motion claims.`);
 }
 details(){const f=this.frames.at(-1);return {observation:f?.t,fetched:f?.fetched,url:f?.url,warning:this.warning||null,nowcast:this.nowcast,nowcastError:this.nowcastError};}
}
