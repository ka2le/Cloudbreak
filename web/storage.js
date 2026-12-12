import { validPoint,pointKey,nowSeconds } from './weather.js';
import {t} from './language.js';
const PREFIX='cloudbreak.web.v1.';
export const DEFAULT_PLACE={id:'uppsala',name:'Uppsala',lat:59.8586,lon:17.6389};
let warningHandler=()=>{};
export function onStorageWarning(fn) {warningHandler=fn;}
const memory=new Map();
function read(key,fallback) {try {return JSON.parse(localStorage.getItem(PREFIX+key))??fallback;}catch{return memory.get(key)??fallback;}}
function write(key,data) {memory.set(key,data);try{localStorage.setItem(PREFIX+key,JSON.stringify(data));return true;}catch{warningHandler(t('Browser storage is unavailable or full. Export your places before closing this page.','Lagringsutrymmet är fullt eller saknas. Exportera dina platser innan du stänger sidan.'));return false;}}
export function validateBook(input) {
  if(!input||!Array.isArray(input.places)||input.places.length>100)throw new Error('Invalid places backup');
  const places=input.places.map(p=>{if(!validPoint(p)||typeof p.id!=='string'||p.id.length>120||p.id==='current')throw new Error('Invalid saved place');return {id:p.id,name:p.name.trim(),lat:p.lat,lon:p.lon,...(typeof p.detail==='string'&&p.detail?{detail:p.detail.slice(0,200)}:{})};});
  if(new Set(places.map(p=>p.id)).size!==places.length)throw new Error('Duplicate place identities');
  const current=validPoint(input.current)&&Number.isFinite(input.current.fixed)?{id:'current',name:'Current location',lat:input.current.lat,lon:input.current.lon,fixed:input.current.fixed}:null;
  if(!places.length&&!current)throw new Error('A saved place is needed');
  const selected=input.selected==='current'&&current?'current':places.some(p=>p.id===input.selected)?input.selected:places[0]?.id??'current';
  return {places,selected,favourite:places.some(p=>p.id===input.favourite)?input.favourite:null,current,query:typeof input.query==='string'?input.query.slice(0,100):'',drafts:Object.fromEntries(Object.entries(input.drafts||{}).filter(([id,v])=>places.some(p=>p.id===id)&&typeof v==='string'&&v.length<=100))};
}
export function loadBook() {try{return validateBook(read('places',null));}catch{return {places:[{...DEFAULT_PLACE}],selected:'uppsala',favourite:'uppsala',current:null,query:'',drafts:{}};}}
export const loadLanguage=()=>read('language','en');
export const saveLanguage=code=>write('language',code);
export const saveBook=b=>write('places',b);
export function selectedPoint(b) {return b.selected==='current'?b.current:b.places.find(p=>p.id===b.selected)||b.places[0];}
export function exportBook(b) {return {app:'Cloudbreak',version:1,exportedAt:new Date().toISOString(),book:b};}
export function parseBackup(text) {const v=JSON.parse(text);if(v.app!=='Cloudbreak'||v.version!==1)throw new Error('Choose a Cloudbreak web backup (version 1)');return validateBook(v.book);}
export function mergeBooks(current,incoming) {
  const result=structuredClone(current);
  for(const p of incoming.places) {
    const same=result.places.find(v=>pointKey(v)===pointKey(p));
    if(same)continue;
    const id=result.places.some(v=>v.id===p.id)?crypto.randomUUID():p.id;
    if(result.places.length>=100)throw new Error('A maximum of 100 saved places is supported');
    result.places.push({...p,id});if(incoming.drafts[p.id]!==undefined)result.drafts[id]=incoming.drafts[p.id];
  }
  if(!result.current&&incoming.current)result.current=incoming.current;
  if(!result.favourite&&incoming.favourite) {const p=incoming.places.find(v=>v.id===incoming.favourite);result.favourite=result.places.find(v=>pointKey(v)===pointKey(p))?.id??null;}
  return validateBook(result);
}
export function readCache() {const cache=read('responses',{});return cache&&typeof cache==='object'&&!Array.isArray(cache)?cache:{};}
let responses=readCache();
const inflight=new Map();
const cooldowns=new Map();
export function cachedResponse(url) {const r=responses[url];return r&&Number.isFinite(r.fetched)&&Number.isFinite(r.expires)&&r.body?r:null;}
function persistResponses() {
  const entries=Object.entries(responses).sort((a,b)=>b[1].fetched-a[1].fetched).slice(0,24);
  let total=0;responses={};
  for(const [key,val]of entries) {const size=JSON.stringify(val).length;if(total+size>2_500_000)continue;total+=size;responses[key]=val;}
  write('responses',responses);
}
export function isSafeProviderURL(url) {
  try {const u=new URL(url);return u.protocol==='https:'&&['api.open-meteo.com','geocoding-api.open-meteo.com','api.met.no','opendata-download-radar.smhi.se'].includes(u.hostname);}catch{return false;}
}
export async function fetchJSON(url,{ttl=1800,validate=x=>x,signal}={}) {
  if(!isSafeProviderURL(url))throw new Error('Unsupported provider');
  const old=cachedResponse(url),now=nowSeconds();
  if(old&&old.expires>now) return {data:validate(old.body,old.fetched),fetched:old.fetched,cached:true};
  if((cooldowns.get(url)||0)>now)throw new Error('Provider asks us to wait before retrying');
  const existing=inflight.get(url);
  if(existing&&!existing.signal?.aborted)return existing.request;
  const request=(async()=>{
    const controller=new AbortController();const timeout=setTimeout(()=>controller.abort(),20000);
    const abort=()=>controller.abort();signal?.addEventListener('abort',abort,{once:true});
    if(signal?.aborted)controller.abort();
    try {
      // Simple browser request: automatic Origin identifies us to MET; custom headers cause unsupported preflights.
      const r=await fetch(url,{signal:controller.signal,credentials:'omit',cache:'default'});
      if(!r.ok) {
        const retry=r.headers.get('Retry-After');const delay=/^\d+$/.test(retry||'')?Number(retry):Math.max(60,(Date.parse(retry)-Date.now())/1000)||60;
        cooldowns.set(url,now+Math.max(r.status===429?300:60,delay));throw new Error(`Provider returned HTTP ${r.status}`);
      }
      const body=await r.json();const fetched=nowSeconds();const data=validate(body,fetched);
      const cacheAge=Number((r.headers.get('Cache-Control')||'').match(/max-age=(\d+)/)?.[1]||0);
      const expiry=Date.parse(r.headers.get('Expires')||'')/1000;
      responses[url]={body,fetched,expires:Math.max(fetched+ttl,fetched+cacheAge,Number.isFinite(expiry)?expiry:0)};
      persistResponses();return {data,fetched,cached:false};
    } finally {clearTimeout(timeout);signal?.removeEventListener('abort',abort);}
  })();
  inflight.set(url,{request,signal});try{return await request;}catch(e){if(e.name!=='AbortError')cooldowns.set(url,Math.max(cooldowns.get(url)||0,nowSeconds()+60));throw e;}finally{if(inflight.get(url)?.request===request)inflight.delete(url);}
}
export function loadForecast(url,parse) {const cached=cachedResponse(url);if(!cached)return null;try {return parse(cached.body,cached.fetched);}catch{return null;}}
export function saveSnapshot(p,f) {
  const raw=read('history',{});const all=raw&&typeof raw==='object'&&!Array.isArray(raw)?raw:{};const key=pointKey(p);
  const history=Array.isArray(all[key])?all[key].filter(x=>x?.fetched>nowSeconds()-7*86400&&Array.isArray(x.hours)):[];
  const fingerprint=v=>JSON.stringify([v.hours,v.solar]);
  if(!history.length||fingerprint(history.at(-1))!==fingerprint(f))history.push(f);
  all[key]=history.slice(-6);
  const keys=Object.keys(all).sort((a,b)=>(all[b]?.at(-1)?.fetched||0)-(all[a]?.at(-1)?.fetched||0));
  for(const k of keys.slice(6))delete all[k];write('history',all);
}
export function snapshots(p) {const v=read('history',{})?.[pointKey(p)];return Array.isArray(v)?v.filter(f=>Array.isArray(f?.hours)&&f.fetched>nowSeconds()-7*86400):[];}
