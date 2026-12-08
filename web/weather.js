export const ZONE='Europe/Stockholm';
export const HOUR=3600;
export const nowSeconds=()=>Math.floor(Date.now()/1000);
export const finite=v=>typeof v==='number'&&Number.isFinite(v);
export const value=(v,d=1)=>finite(v)?(Math.abs(v)<.5*10**(-d)?0:v).toFixed(d):'—';
export const time=t=>new Intl.DateTimeFormat('en-GB',{timeZone:ZONE,hour:'2-digit',minute:'2-digit'}).format(t*1000);
export const dateLabel=t=>new Intl.DateTimeFormat('en-GB',{timeZone:ZONE,weekday:'short',day:'numeric',month:'short'}).format(t*1000);
export const stamp=t=>finite(t)?`${dateLabel(t)} ${time(t)}`:'Unavailable';
export const dayKey=t=>new Intl.DateTimeFormat('sv-SE',{timeZone:ZONE,year:'numeric',month:'2-digit',day:'2-digit'}).format(t*1000);
export function dayStart(key) {
  const [y,m,d]=key.split('-').map(Number);
  const utc=Date.UTC(y,m-1,d)/1000;
  // Stockholm is at most two hours ahead of UTC. Identify the first actual local midnight.
  for(let t=utc-3*HOUR;t<=utc+HOUR;t+=HOUR) if(dayKey(t)===key && time(t)==='00:00') return t;
  throw new Error('Invalid local date');
}
export function nextDay(key) { const d=new Date(`${key}T12:00:00Z`);d.setUTCDate(d.getUTCDate()+1);return d.toISOString().slice(0,10); }
export function isoWeek(t) {
  const d=new Date(`${dayKey(t)}T12:00:00Z`);d.setUTCDate(d.getUTCDate()+4-(d.getUTCDay()||7));
  return Math.ceil(((d-new Date(Date.UTC(d.getUTCFullYear(),0,1)))/86400000+1)/7);
}
export const pointKey=p=>`${p.lat.toFixed(4)},${p.lon.toFixed(4)}`;
export function validPoint(p) {return p&&typeof p.name==='string'&&p.name.trim().length>0&&p.name.length<=100&&finite(p.lat)&&p.lat>=-90&&p.lat<=90&&finite(p.lon)&&p.lon>=-180&&p.lon<=180;}
export function forecastURL(p) {
  const u=new URL('https://api.open-meteo.com/v1/forecast');
  Object.entries({latitude:p.lat.toFixed(4),longitude:p.lon.toFixed(4),hourly:'temperature_2m,is_day,precipitation_probability,precipitation,rain,showers,snowfall,weather_code,wind_speed_10m,wind_gusts_10m,wind_direction_10m',daily:'sunrise,sunset',forecast_days:4,past_days:2,wind_speed_unit:'ms',timeformat:'unixtime',timezone:ZONE}).forEach(([k,v])=>u.searchParams.set(k,v));return u.href;
}
export function parseForecast(raw,fetched=nowSeconds()) {
  const h=raw?.hourly,u=raw?.hourly_units;
  if(!Array.isArray(h?.time)||h.time.length<2||h.time.length>300||u?.time!=='unixtime'||u?.temperature_2m!=='°C'||u?.precipitation!=='mm'||u?.precipitation_probability!=='%'||u?.wind_speed_10m!=='m/s'||u?.wind_gusts_10m!=='m/s') throw new Error('Forecast format or units changed');
  const number=(field,i,low=-Infinity,high=Infinity)=>{const v=h[field]?.[i];return finite(v)&&v>=low&&v<=high?v:null;};
  const hours=h.time.map((t,i)=>{
    if(!Number.isInteger(t)||i>0&&t-h.time[i-1]!==HOUR) throw new Error('Forecast hours are not contiguous UTC instants');
    const rain=number('rain',i,0),showers=number('showers',i,0);
    return {t,temperature:number('temperature_2m',i,-100,70),amount:number('precipitation',i,0),probability:number('precipitation_probability',i,0,100),rain:rain===null&&showers===null?null:(rain||0)+(showers||0),snow:number('snowfall',i,0),code:number('weather_code',i,0,99),isDay:number('is_day',i,0,1),wind:number('wind_speed_10m',i,0),gust:number('wind_gusts_10m',i,0),direction:number('wind_direction_10m',i,0,360)};
  });
  const solar=[];
  for(const kind of ['sunrise','sunset']) for(const t of raw.daily?.[kind]||[]) if(Number.isInteger(t)&&t>0) solar.push({t,kind});
  return {hours,solar:solar.sort((a,b)=>a.t-b.t),fetched,url:null};
}
export function hourlyBuckets(forecast,first,through) {
  const map=new Map(forecast.hours.map(h=>[h.t,h]));const result=[];
  for(let t=first;t<through;t+=HOUR) {
    const s=map.get(t),p=map.get(t+HOUR);
    result.push({start:t,end:t+HOUR,temperature:s?.temperature??null,high:null,wind:s?.wind??null,direction:s?.direction??null,code:s?.code??null,isDay:s?.isDay??null,amount:p?.amount??null,probability:p?.probability??null,gust:p?.gust??null,snow:p?.snow??null,rain:p?.rain??null,partial:{}});
  }return result;
}
export function dailyBuckets(forecast,firstKey,through) {
  const result=[];
  for(let key=firstKey,start=dayStart(key);start<through;key=nextDay(key),start=dayStart(key)) {
    const end=dayStart(nextDay(key));const hours=hourlyBuckets(forecast,start,Math.min(end,through));const expected=(end-start)/HOUR;
    const collect=k=>hours.map(h=>h[k]).filter(finite);
    const partial={};for(const k of ['amount','probability','temperature','wind','gust']) partial[k]=collect(k).length!==expected;
    const sum=k=>collect(k).length?collect(k).reduce((a,b)=>a+b,0):null;
    const min=k=>collect(k).length?Math.min(...collect(k)):null;
    const max=k=>collect(k).length?Math.max(...collect(k)):null;
    const noon=hours.find(h=>time(h.start)==='12:00');
    const vectors=hours.filter(h=>finite(h.wind)&&finite(h.direction));
    const east=vectors.reduce((v,h)=>v+Math.sin(h.direction*Math.PI/180)*h.wind,0),north=vectors.reduce((v,h)=>v+Math.cos(h.direction*Math.PI/180)*h.wind,0),weight=vectors.reduce((v,h)=>v+h.wind,0);
    result.push({start,end,amount:sum('amount'),probability:max('probability'),temperature:min('temperature'),high:max('temperature'),wind:collect('wind').length?sum('wind')/collect('wind').length:null,gust:max('gust'),direction:weight>0&&Math.hypot(east,north)/weight>.25?(Math.atan2(east,north)*180/Math.PI+360)%360:null,code:noon?.code??null,isDay:noon?.isDay??null,snow:sum('snow'),rain:sum('rain'),partial});
  }return result;
}
export function solarElevation(t,p) {
  const c=(t/86400+2440587.5-2451545)/36525,r=d=>d*Math.PI/180;
  const longitude=(280.46646+c*(36000.76983+c*.0003032))%360;
  const anomaly=357.52911+c*(35999.05029-.0001537*c),e=.016708634-c*(.000042037+.0000001267*c);
  const center=Math.sin(r(anomaly))*(1.914602-c*(.004817+.000014*c))+Math.sin(r(2*anomaly))*(.019993-.000101*c)+Math.sin(r(3*anomaly))*.000289;
  const omega=125.04-1934.136*c,apparent=longitude+center-.00569-.00478*Math.sin(r(omega));
  const obl=23+(26+(21.448-c*(46.815+c*(.00059-c*.001813)))/60)/60+.00256*Math.cos(r(omega));
  const decl=Math.asin(Math.sin(r(obl))*Math.sin(r(apparent))),y=Math.tan(r(obl)/2)**2;
  const equation=4*180/Math.PI*(y*Math.sin(2*r(longitude))-2*e*Math.sin(r(anomaly))+4*e*y*Math.sin(r(anomaly))*Math.cos(2*r(longitude))-.5*y*y*Math.sin(4*r(longitude))-1.25*e*e*Math.sin(2*r(anomaly)));
  const minutes=((t%86400)/60+equation+4*p.lon)%1440;
  const angle=r(((minutes+1440)%1440)/4-180),lat=r(p.lat);
  return Math.asin(Math.max(-1,Math.min(1,Math.sin(lat)*Math.sin(decl)+Math.cos(lat)*Math.cos(decl)*Math.cos(angle))))*180/Math.PI;
}
export function civilDusk(key,p) {
  const start=dayStart(key),end=dayStart(nextDay(key));let previous=start,e=solarElevation(start,p);
  while(previous<end) {
    const next=Math.min(previous+600,end),ne=solarElevation(next,p);
    if(e> -6&&ne<=-6) {let low=previous,high=next;while(high-low>1) {const mid=Math.floor((high+low)/2);if(solarElevation(mid,p)>-6)low=mid;else high=mid;}return high<end?high:null;}
    previous=next;e=ne;
  }return null;
}
export function solarEvents(forecast,p) {
  const events=[...forecast.solar];
  for(const key of new Set(forecast.hours.map(h=>dayKey(h.t)))) {const t=civilDusk(key,p);if(t)events.push({t,kind:'dusk'});}
  return events.sort((a,b)=>a.t-b.t);
}
const rainCodes=[51,53,55,56,57,61,63,65,66,67,80,81,82],snowCodes=[71,73,75,77,85,86];
export function weatherType(b) {return b.rain>0&&b.snow>0?'mixed':snowCodes.includes(b.code)?'snow':rainCodes.includes(b.code)?'rain':null;}
export function describeWeather(b) {
  if(weatherType(b)==='mixed')return 'Mixed rain and snow';
  const c=b.code;
  if(c===null)return 'Weather unavailable';
  if([56,57,66,67].includes(c))return 'Freezing rain';
  if(c>=95)return 'Thunderstorm';
  if(weatherType(b)==='snow')return 'Snow';
  if(weatherType(b)==='rain')return [51,53,55].includes(c)?'Drizzle':'Rain';
  if(c===45)return 'Fog';if(c===48)return 'Freezing fog';if(c===0)return b.isDay===0?'Clear night':'Clear sky';
  if(c===1||c===2)return 'Partly cloudy';if(c===3)return 'Overcast';return 'Weather unavailable';
}
export function parseNowcast(raw,fetched=nowSeconds()) {
  const meta=raw?.properties?.meta;if(!meta||!Array.isArray(raw.properties.timeseries)||meta.units?.precipitation_rate!=='mm/h')throw new Error('Nowcast format or units changed');
  const updated=Date.parse(meta.updated_at)/1000;if(!finite(updated))throw new Error('Invalid nowcast update');
  return {updated,fetched,coverage:meta.radar_coverage,samples:raw.properties.timeseries.map(s=>({t:Date.parse(s.time)/1000,rate:finite(s.data?.instant?.details?.precipitation_rate)&&s.data.instant.details.precipitation_rate>=0?s.data.instant.details.precipitation_rate:null,symbol:s.data?.next_1_hours?.summary?.symbol_code??null})).filter(s=>finite(s.t))};
}
export function compareForecasts(old,current,now=nowSeconds()) {
  const map=new Map(old.hours.map(h=>[h.t,h]));const changes=[];
  for(const h of current.hours) {const before=map.get(h.t);if(h.t-HOUR<now||!before)continue;
    if(['amount','probability','temperature'].some(k=>finite(h[k])&&finite(before[k])&&Math.abs(h[k]-before[k])>= (k==='probability'?1:.1)))changes.push({t:h.t,before,after:h});
  }return changes;
}
export function forecastFreshness(f,now=nowSeconds()) {if(!f)return 'unavailable';if(now-f.fetched>10800||!f.hours.some(h=>h.t>now))return 'stale';return 'fresh';}
export function project(p) {
  const a=6378137,f=1/298.257222101,e2=f*(2-f),ep=e2/(1-e2),lat=p.lat*Math.PI/180,l=(p.lon-15)*Math.PI/180;
  const n=a/Math.sqrt(1-e2*Math.sin(lat)**2),t=Math.tan(lat)**2,c=ep*Math.cos(lat)**2,aa=Math.cos(lat)*l;
  const m=a*((1-e2/4-3*e2**2/64-5*e2**3/256)*lat-(3*e2/8+3*e2**2/32+45*e2**3/1024)*Math.sin(2*lat)+(15*e2**2/256+45*e2**3/1024)*Math.sin(4*lat)-35*e2**3/3072*Math.sin(6*lat));
  return {east:500000+.9996*n*(aa+(1-t+c)*aa**3/6+(5-18*t+t*t+72*c-58*ep)*aa**5/120),north:.9996*(m+n*Math.tan(lat)*(aa**2/2+(5-t+9*c+4*c*c)*aa**4/24+(61-58*t+t*t+600*c-330*ep)*aa**6/720))};
}
export function radarPixel(p) {const q=project(p);return {x:(q.east-126648.404)/2014.9581656,y:(7771252.876-q.north)/2014.9581656};}
export const RADAR_BASE='https://opendata-download-radar.smhi.se/api/version/latest/area/sweden/product/comp';
export function parseRadar(raw) {
  if(raw?.timeZone!=='UTC')throw new Error('Unknown radar timezone');
  return (raw.files||raw.lastFiles||[]).flatMap(f=>{const url=f.formats?.find(v=>v.key==='png')?.link;const t=Date.parse(f.valid?.replace(' ','T')+':00Z')/1000;return finite(t)&&url?.startsWith(RADAR_BASE+'/')&&!url.includes('/latest.')?[{t,url}]:[];}).filter((v,i,a)=>a.findIndex(x=>x.t===v.t)===i).sort((a,b)=>a.t-b.t);
}
// Matches the native weather gesture: half-distance resistance and a latch until release.
export class PullRefreshGesture {
  constructor(threshold = 80) { this.threshold=threshold; this.release(); }
  drag(delta, refreshing = false) {
    if(this.triggered) return false;
    if(refreshing) return false;
    this.distance=Math.max(0,Math.min(this.threshold,this.distance+delta*.5));
    if(this.distance>=this.threshold) { this.distance=0; this.triggered=true; return true; }
    return false;
  }
  release() { this.distance=0; this.triggered=false; }
}
