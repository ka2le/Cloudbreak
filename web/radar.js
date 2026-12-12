import {t} from './language.js';
import { freshNowcast,RADAR_BASE,radarPixel,parseRadar,parseNowcast,nowSeconds,time,stamp,pointKey,value,finite } from './weather.js';
import {fetchJSON} from './storage.js';
import {icon} from './icons.js';
const $=id=>document.getElementById(id);
const CACHE='cloudbreak.web.radar.v1.'+encodeURIComponent(new URL('./',import.meta.url).pathname);
const messages={
 'This place is outside the Swedish radar image.':'Platsen ligger utanför den svenska radarbilden.',
 'Point nowcast is limited to the Nordic region.':'Korttidsprognosen är begränsad till Norden.',
 'No recent SMHI radar observations are available':'Aktuella radarobservationer från SMHI saknas.',
 'Radar images could not be loaded or decoded. Retry after checking your connection.':'Kunde inte hämta eller visa radarbilderna. Kontrollera anslutningen och försök igen.',
 'Some observations are missing; time gaps are retained.':'Vissa observationer saknas. Tidsluckor behålls.',
 'Loading point nowcast…':'Hämtar korttidsprognos…',
 'Point nowcast unavailable. Forecast and radar remain usable.':'Korttidsprognosen saknas. Prognos och radar kan fortfarande användas.',
 'Point nowcast has no usable radar coverage.':'Korttidsprognosen saknar användbar radartäckning.',
 'Point nowcast is old; no fresh rates are shown.':'Korttidsprognosen är gammal. Aktuella värden saknas.',
 'No upcoming point-rate samples available.':'Kommande värden för platsen saknas.'
};
const radarMessage=message=>t(message,messages[message]??message);
const cities=[{name:'Stockholm',lat:59.3293,lon:18.0686},{name:'Gävle',lat:60.6749,lon:17.1413},{name:'Västerås',lat:59.6099,lon:16.5448}];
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
 constructor(onUpdate){this.frames=[];this.index=0;this.followLatest=true;this.point=null;this.active=false;this.onUpdate=onUpdate;this.updated=0;this.loading=false;this.nowcast=null;this.nowcastError=null;
  $('radar-play').onclick=()=>this.toggle();$('radar-latest').onclick=()=>{this.pause();this.followLatest=true;this.index=this.frames.length-1;this.draw();};
  $('radar-range').oninput=e=>{this.pause();this.followLatest=false;this.index=+e.target.value;this.draw();};
  this.observer=new ResizeObserver(()=>this.draw());this.observer.observe($('radar-map'));
 }
 setPoint(p){if(this.point&&pointKey(p)===pointKey(this.point)){this.point=p;this.draw();return;}this.cancel();this.warning=null;this.nowcastMessage=null;this.symbolRevision=null;
  $('radar-notice').hidden=true;
  $('radar-time').textContent='';$('radar-first').textContent=$('radar-last').textContent='—';
  $('radar-canvas').width=0;
  for(const f of this.frames)f.bitmap.close();this.frames=[];this.index=0;this.followLatest=true;this.point=p;this.updated=0;this.nowcast=null;this.nowcastError=null;this.draw();if(this.active)this.load();}
 show(active){this.active=active;if(!active)this.cancelRadar();else{this.draw();this.renderNowcast();this.load();}}
 cancel(){this.metController?.abort();this.metController=null;this.cancelRadar();}
 cancelRadar(){if(this.loading)this.updated=0;this.pause();this.controller?.abort();this.controller=null;this.loading=false;}
 pause(){clearInterval(this.timer);this.timer=null;$('radar-play').innerHTML=icon('play');$('radar-play').setAttribute('aria-label',t('Play radar observations','Spela upp radarobservationer'));}
 toggle(){if(this.timer){this.pause();return;}if(this.frames.length<2)return;$('radar-play').innerHTML=icon('pause');$('radar-play').setAttribute('aria-label',t('Pause radar observations','Pausa radarobservationer'));this.timer=setInterval(()=>{if(!this.active||document.hidden){this.pause();return;}this.followLatest=false;this.index=(this.index+1)%this.frames.length;this.draw();},650);}
 async load(){
  if(!this.point||this.loading||!this.active||document.hidden)return;
  const pos=radarPixel(this.point);
  if(pos.x<0||pos.y<0||pos.x>=471||pos.y>=887){this.error('This place is outside the Swedish radar image.');this.renderNowcast('Point nowcast is limited to the Nordic region.');return;}
  if(nowSeconds()-this.updated<300){this.draw();return;}
  this.loading=true;this.updated=nowSeconds();const controller=new AbortController();this.controller=controller;const key=pointKey(this.point);
  if(!this.frames.length){$('radar-empty').hidden=false;$('radar-empty').textContent=t('Loading radar observations…','Hämtar radarobservationer…');}
  this.loadNowcast();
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
     const selectedTime=this.frames[this.index]?.t;
     this.frames.push({...f,bitmap,fetched:nowSeconds()});this.frames.sort((a,b)=>a.t-b.t);this.index=this.followLatest?this.frames.length-1:Math.max(0,this.frames.findIndex(v=>v.t===selectedTime));this.draw();
    }catch(e){if(controller.signal.aborted)return;failures++;}
   }
   const selectedTime=this.frames[this.index]?.t;
   for(const f of this.frames.filter(f=>f.t<now-5400))f.bitmap.close();this.frames=this.frames.filter(f=>f.t>=now-5400);this.index=this.followLatest?this.frames.length-1:Math.max(0,this.frames.findIndex(v=>v.t===selectedTime));
   if(!this.frames.length)throw new Error('Radar images could not be loaded or decoded. Retry after checking your connection.');
   this.warning=failures?'Some observations are missing; time gaps are retained.':null;this.draw();
  }catch(e){if(!controller.signal.aborted)this.error(e.message);}
  finally{if(this.controller===controller){this.loading=false;this.onUpdate?.();}}
 }
 error(message){this.warning=message;const el=$('radar-notice');el.textContent=radarMessage(message);el.hidden=!this.frames.length;if(!this.frames.length){$('radar-empty').textContent=radarMessage(message);$('radar-empty').hidden=false;}$('radar-play').disabled=this.frames.length<2;}
 // The forecast needs MET symbols even when the regional map is closed.
 // A tab switch may abort SMHI frames, but only a location/visibility change cancels MET.
 async loadNowcast(){
  if(!this.point||this.metController||document.hidden)return;
  const p=this.point,pos=radarPixel(p);
  if(pos.x<0||pos.y<0||pos.x>=471||pos.y>=887){
   this.renderNowcast('Point nowcast is limited to the Nordic region.');return;
  }
  const controller=this.metController=new AbortController();
  if(!this.nowcast)this.renderNowcast('Loading point nowcast…');
  const url=`https://api.met.no/weatherapi/nowcast/2.0/complete?lat=${p.lat.toFixed(4)}&lon=${p.lon.toFixed(4)}`;
  try{
   const r=await fetchJSON(url,{ttl:300,validate:parseNowcast,signal:controller.signal});
   if(controller.signal.aborted)return;
   this.nowcast=r.data;this.nowcastError=null;this.renderNowcast();
  }catch(e){
   if(controller.signal.aborted)return;
   this.nowcastError=e.message;
   this.renderNowcast('Point nowcast unavailable. Forecast and radar remain usable.');
  }finally{
   if(this.metController===controller){
    this.metController=null;
    const valid=freshNowcast(this.nowcast,nowSeconds());
    const revision=valid?this.nowcast.fetched:null;
    this.onUpdate?.(revision!==this.symbolRevision);
    this.symbolRevision=revision;
   }
  }
 }
 localize(){
  $('radar-play').setAttribute('aria-label',this.timer?t('Pause radar observations','Pausa radarobservationer'):t('Play radar observations','Spela upp radarobservationer'));
  if(this.warning&&!this.frames.length)this.error(this.warning);
  if(this.loading&&!this.frames.length)$('radar-empty').textContent=t('Loading radar observations…','Hämtar radarobservationer…');
  this.renderNowcast(this.nowcastMessage);
  this.draw();
 }
 renderNowcast(message){
  this.nowcastMessage=message;
  const el=$('nowcast');el.replaceChildren();const head=document.createElement('div');head.className='nowcast-head';const h=document.createElement('h2');h.textContent=t('Next 2 hours · MET Norway','Nästa 2 timmar · MET Norway');const unit=document.createElement('small');unit.textContent='mm/h';head.append(h,unit);el.append(head);
  const f=this.nowcast,now=nowSeconds();
  if(!message&&f&&!freshNowcast(f,now))message=f.coverage!=='ok'?'Point nowcast has no usable radar coverage.':'Point nowcast is old; no fresh rates are shown.';
  const samples=f?.samples.filter(s=>s.t>=now-300&&s.t<=now+7200)||[];
  if(!message&&!samples.length)message='No upcoming point-rate samples available.';
  if(message){const p=document.createElement('p');p.textContent=radarMessage(message);el.append(p);return;}
  const strip=document.createElement('div');strip.className='rate-strip';
  const maxRate=Math.max(1,...samples.map(s=>s.rate).filter(finite));
  for(const s of samples) {const v=document.createElement('div');v.className='rate-bar';v.style.height=finite(s.rate)?Math.max(1,s.rate/maxRate*100)+'%':'0';v.setAttribute('aria-label',`${time(s.t)}: ${value(s.rate)} mm/h`);strip.append(v);}el.append(strip);
  const axis=document.createElement('div');axis.className='rate-axis';for(const label of [time(samples[0].t),`0–${value(maxRate)} mm/h`,time(samples.at(-1).t)]){const span=document.createElement('span');span.textContent=label;axis.append(span);}el.append(axis);
 }
 draw(){
  if(!this.active)return;
  $('radar-play').disabled=this.frames.length<2;$('radar-range').disabled=this.frames.length<2;$('radar-latest').disabled=!this.frames.length;
  if(!this.frames.length)return;
  this.index=Math.max(0,Math.min(this.index,this.frames.length-1));const frame=this.frames[this.index];
  $('radar-empty').hidden=true;$('radar-range').max=this.frames.length-1;$('radar-range').value=this.index;$('radar-range').setAttribute('aria-valuetext',stamp(frame.t));
  $('radar-time').textContent=time(frame.t);$('radar-time').dateTime=new Date(frame.t*1000).toISOString();$('radar-time').setAttribute('aria-label',stamp(frame.t));
  $('radar-first').textContent=time(this.frames[0].t);$('radar-last').textContent=time(this.frames.at(-1).t);
  const old=nowSeconds()-this.frames.at(-1).t>900;
  $('radar-notice').textContent=old?t('Old radar observations. See the observation time below.','Gamla radarobservationer. Se observationstiden.'):radarMessage(this.warning)||'';$('radar-notice').hidden=!old&&!this.warning;
  const canvas=$('radar-canvas'),rect=canvas.getBoundingClientRect();if(!rect.width||!rect.height)return;
  const dpr=Math.min(window.devicePixelRatio||1,2);canvas.width=Math.round(rect.width*dpr);canvas.height=Math.round(rect.height*dpr);const ctx=canvas.getContext('2d');ctx.scale(dpr,dpr);
  const w=rect.width,h=rect.height,p=radarPixel(this.point),span=150,scale=Math.min(w,h)/span;
  const left=Math.max(0,Math.min(321,p.x-75)),top=Math.max(0,Math.min(737,p.y-75));const ox=(w-span*scale)/2,oy=(h-span*scale)/2;
  ctx.fillStyle='#15232b';ctx.fillRect(0,0,w,h);ctx.strokeStyle='#263a46';ctx.lineWidth=1;
  for(let i=1;i<=5;i++){const x=w*i/6,y=h*i/6;ctx.beginPath();ctx.moveTo(x,0);ctx.lineTo(x,h);ctx.moveTo(0,y);ctx.lineTo(w,y);ctx.stroke();}
  ctx.imageSmoothingEnabled=true;ctx.imageSmoothingQuality='high';ctx.drawImage(frame.bitmap,left,top,span,span,ox,oy,span*scale,span*scale);
  ctx.font='10px Roboto,Arial,sans-serif';ctx.textBaseline='alphabetic';
  const px=ox+(p.x-left)*scale,py=oy+(p.y-top)*scale;
  for(const city of cities){const q=radarPixel(city),x=ox+(q.x-left)*scale,y=oy+(q.y-top)*scale;if(x<0||y<0||x>w||y>h)continue;ctx.fillStyle='#8ea9bc';ctx.beginPath();ctx.arc(x,y,2,0,2*Math.PI);ctx.fill();ctx.strokeStyle='#0b1115';ctx.lineWidth=3;ctx.strokeText(city.name,x+8,y-7);ctx.fillStyle='#cad5db';ctx.fillText(city.name,x+8,y-7);}
  ctx.fillStyle='#b6f28a26';ctx.beginPath();ctx.arc(px,py,11,0,2*Math.PI);ctx.fill();ctx.fillStyle='#0e1417';ctx.beginPath();ctx.arc(px,py,5,0,2*Math.PI);ctx.fill();ctx.fillStyle='#b6f28a';ctx.beginPath();ctx.arc(px,py,3,0,2*Math.PI);ctx.fill();
  ctx.lineWidth=3;ctx.strokeStyle='#0b1115';ctx.strokeText(this.point.name,px+8,py-7);ctx.fillText(this.point.name,px+8,py-7);
  ctx.fillStyle='#95a7b1';ctx.fillText('N ↑',12,23);
  const bar=50000/2014.9581656*scale;ctx.strokeStyle='#f1f6fa';ctx.lineWidth=2;ctx.beginPath();ctx.moveTo(w-bar-15,h-22);ctx.lineTo(w-15,h-22);ctx.stroke();ctx.fillText('50 km',w-bar-15,h-30);
  canvas.setAttribute('aria-label',t(`SMHI radar observation ${stamp(frame.t)}. ${this.point.name} marked in green, north up. About 300 km across. Coverage uncertain.`,`SMHI radarobservation ${stamp(frame.t)}. ${this.point.name} markerad i grönt, norr uppåt. Cirka 300 km bred. Osäker täckning.`));
 }
 details(){const f=this.frames.at(-1);return {observation:f?.t,fetched:f?.fetched,url:f?.url,warning:this.warning||null,nowcast:this.nowcast,nowcastError:this.nowcastError};}
}
