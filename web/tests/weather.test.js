import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {setLanguage} from '../language.js';
import {describeWeather,weatherType,weatherDetail,freshNowcast,forecastURL,pointKey,stamp,HOUR,dayStart,nextDay,time,hourlyBuckets,dailyBuckets,civilDusk,solarElevation,project,radarPixel,parseForecast,parseNowcast,parseRadar,forecastFreshness,compareForecasts,value} from '../weather.js';
const hour=(t,extra={})=>({t,amount:1,probability:70,temperature:10,wind:4,gust:8,direction:350,code:3,isDay:1,rain:1,snow:0,...extra});
function dayForecast(key,extra={}){const start=dayStart(key),end=dayStart(nextDay(key));return {hours:Array.from({length:(end-start)/HOUR+1},(_,i)=>hour(start+i*HOUR,extra)),solar:[],fetched:start};}
test('preceding-hour precipitation and gusts align without shifting temperature or symbols',()=>{
 const f={hours:[hour(0,{temperature:2,code:0,amount:99,gust:99}),hour(HOUR,{temperature:7,code:63,amount:.5,probability:80,gust:9})]};
 const [b]=hourlyBuckets(f,0,HOUR);assert.equal(b.amount,.5);assert.equal(b.probability,80);assert.equal(b.gust,9);assert.equal(b.temperature,2);assert.equal(b.code,0);
});
test('missing period stays unknown; true zero survives',()=>{const f={hours:[hour(0),hour(HOUR,{amount:0,probability:null,gust:null})]};const b=hourlyBuckets(f,0,2*HOUR);assert.equal(b[0].amount,0);assert.equal(b[0].probability,null);assert.equal(b[0].gust,null);assert.equal(b[1].amount,null);});
test('Stockholm daily totals use 23/25 UTC hours and max hourly probability, never their sum',()=>{
 for(const [key,n]of [['2026-03-29',23],['2026-10-25',25]]){const f=dayForecast(key);const [b]=dailyBuckets(f,key,dayStart(nextDay(key)));assert.equal(b.end-b.start,n*HOUR);assert.equal(b.amount,n);assert.equal(b.probability,70);assert.equal(b.partial.amount,false);assert.equal(b.partial.temperature,false);}
 const t=Date.parse('2026-10-25T00:00:00Z')/1000;assert.equal(time(t),'02:00');assert.equal(time(t+HOUR),'02:00');
});
test('partial calendar day marks values and never invents missing noon weather',()=>{const key='2026-12-04',f=dayForecast(key);const [b]=dailyBuckets(f,key,dayStart(key)+8*HOUR);assert.equal(b.amount,8);assert.equal(b.partial.amount,true);assert.equal(b.code,null);f.hours.forEach(h=>h.amount=null);assert.equal(dailyBuckets(f,key,dayStart(nextDay(key)))[0].amount,null);});
test('circular wind average crosses north and opposing wind stays unknown',()=>{const key='2026-12-04',f=dayForecast(key);f.hours.forEach((h,i)=>h.direction=i%2?10:350);assert.ok(Math.min(dailyBuckets(f,key,dayStart(nextDay(key)))[0].direction,360-dailyBuckets(f,key,dayStart(nextDay(key)))[0].direction)<1);f.hours.forEach((h,i)=>h.direction=i%2?180:0);assert.equal(dailyBuckets(f,key,dayStart(nextDay(key)))[0].direction,null);});
test('civil dusk matches the independent USNO Uppsala fixture, with no polar fallback',async()=>{
 const raw=JSON.parse(await readFile(new URL('../../app/src/test/resources/fixtures/usno-uppsala-2026-10-24.json',import.meta.url),'utf8'));
 const expected=raw.properties.data.sundata.find(v=>v.phen==='End Civil Twilight').time;
 const t=civilDusk('2026-10-24',{lat:59.8586,lon:17.6389}),[h,m]=expected.split(':').map(Number);
 assert.ok(Math.abs(t-(dayStart('2026-10-24')+h*HOUR+m*60))<120);assert.ok(solarElevation(t-60,{lat:59.8586,lon:17.6389})>-6);assert.ok(solarElevation(t+60,{lat:59.8586,lon:17.6389})<-6);assert.equal(civilDusk('2026-06-21',{lat:62.3908,lon:17.3069}),null);
});
test('SWEREF projection matches the existing independent Uppsala reference and radar grid',()=>{const p=project({lat:59.8586,lon:17.6389});assert.ok(Math.abs(p.east-647793.486127)<.02);assert.ok(Math.abs(p.north-6638608.056369)<.02);const q=radarPixel({lat:59.8586,lon:17.6389});assert.ok(Math.abs(q.x-258.638)<.001);assert.ok(Math.abs(q.y-562.118)<.001);});
test('provider parser validates units, preserves nulls and refuses irregular timestamps',()=>{const raw={hourly_units:{time:'unixtime',temperature_2m:'°C',precipitation:'mm',precipitation_probability:'%',wind_speed_10m:'m/s',wind_gusts_10m:'m/s'},hourly:{time:[0,3600],temperature_2m:[null,3],precipitation:[0,null],precipitation_probability:[null,120]},daily:{sunrise:[null,0,99],sunset:[200]}};const f=parseForecast(raw,123);assert.equal(f.hours[0].temperature,null);assert.equal(f.hours[0].amount,0);assert.equal(f.hours[1].probability,null);assert.equal(f.solar.length,2);raw.hourly_units.wind_speed_10m='km/h';assert.throws(()=>parseForecast(raw));raw.hourly_units.wind_speed_10m='m/s';raw.hourly.time=[0,7200];assert.throws(()=>parseForecast(raw));});
test('existing captured provider fixtures parse without invented weather fields or latest radar identities',async()=>{
 const fixture=async name=>JSON.parse(await readFile(new URL('../../app/src/test/resources/fixtures/'+name,import.meta.url),'utf8'));
 const raw=await fixture('open-meteo.json'),f=parseForecast(raw,123);assert.equal(f.hours.length,120);assert.equal(f.hours[0].temperature,11.5);assert.equal(f.hours[0].code,null);assert.equal(f.hours[0].amount,0);
 const n=parseNowcast(await fixture('met-nowcast.json'),123);assert.equal(n.coverage,'ok');assert.equal(n.samples[0].rate,.2);assert.equal(n.samples[0].symbol,'rain');
 const frames=parseRadar(await fixture('smhi-day.json'));assert.ok(frames.length>50);assert.ok(frames.every(v=>v.url.endsWith('.png')));assert.deepEqual(parseRadar(await fixture('smhi-product.json')),[]);
});
test('nowcast rates retain missing coverage metadata separately from forecast quantities',()=>{const raw={properties:{meta:{updated_at:'2026-12-04T08:00:00Z',radar_coverage:'no',units:{precipitation_rate:'mm/h'}},timeseries:[{time:'2026-12-04T08:00:00Z',data:{instant:{details:{}}}}]}};const n=parseNowcast(raw);assert.equal(n.coverage,'no');assert.equal(n.samples[0].rate,null);});
test('radar discovery accepts dated PNGs and excludes mutable latest and unrelated hosts',()=>{const base='https://opendata-download-radar.smhi.se/api/version/latest/area/sweden/product/comp';const r=parseRadar({timeZone:'UTC',files:[{valid:'2026-12-04 08:00',formats:[{key:'png',link:base+'/2026/12/04/radar.png'}]},{valid:'2026-12-04 08:05',formats:[{key:'png',link:base+'/latest.png'}]}]});assert.equal(r.length,1);assert.equal(r[0].t,Date.parse('2026-12-04T08:00:00Z')/1000);});
test('fresh fetch does not freshen an expired horizon; comparisons only use actual shared future times',()=>{assert.equal(forecastFreshness({fetched:20000,hours:[{t:100}]},20000),'stale');const old={hours:[hour(3600),hour(7200)]},latest={hours:[hour(3600,{amount:5}),hour(7200,{amount:3})]};const changes=compareForecasts(old,latest,3600);assert.equal(changes.length,1);assert.equal(changes[0].t,7200);assert.equal(value(-.1,0),'0');});
const met={updated:500,fetched:600,coverage:'ok',samples:[{t:450,symbol:'snowshowers_day',rate:9}]};
test('compare types only in the covered next hour, keep Open-Meteo quantities and metadata',()=>{
 const f={hours:[hour(0,{code:61}),hour(HOUR,{code:61}),hour(2*HOUR,{code:61}),hour(3*HOUR,{code:61})]};
 const [current,next,later]=hourlyBuckets(f,0,3*HOUR,met,650);
 assert.equal(weatherType(current),'mixed');assert.equal(weatherType(next),'mixed');assert.equal(weatherType(later),'rain');
 assert.equal(current.amount,1);assert.equal(current.probability,70);
 assert.match(weatherDetail(current),/snowshowers_day.*updated.*fetched.*different forecasts/);
 assert.equal(freshNowcast(met,1400),true);
 for(const bad of [{coverage:'no'},{updated:-251},{updated:651},{fetched:-251},{fetched:651}]){
  const [b]=hourlyBuckets(f,0,HOUR,{...met,...bad},650);
  assert.equal(weatherType(b),'rain');assert.equal(b.symbol,null);
 }
});
test('use the latest valid MET symbol or no type at the exact end, preserve thunder and freezing fog',()=>{
 const f={hours:[hour(0,{code:95}),hour(HOUR,{code:48})]};
 const newer={...met,samples:[...met.samples,{t:600,symbol:'heavysleetshowersandthunder_night'}]};
 assert.equal(describeWeather(hourlyBuckets(f,0,HOUR,newer,650)[0]),'Thunderstorms with mixed rain and snow');
 const [end]=hourlyBuckets(f,HOUR,2*HOUR,{...met,samples:[{t:0,symbol:'rain'}]},650);
 assert.equal(describeWeather(end),'Freezing fog');assert.equal(end.symbol,null);
});
test('daily symbols and amount coverage come from their own windows, rain then snow does not imply mixed at noon',()=>{
 const key='2026-03-29',f=dayForecast(key,{code:61}),start=dayStart(key);
 f.hours[1].snow=0.1;f.hours[2].amount=null;
 const [day]=dailyBuckets(f,key,dayStart(nextDay(key)));
 assert.equal(weatherType(day),'rain');assert.equal(day.coverage,22/23);assert.ok(day.hasSnow);
 const [partial]=dailyBuckets(f,key,start+4*HOUR);
 assert.equal(weatherType(partial),null);assert.equal(partial.coverage,3/23);
});
test('include the current interval, retaining unknown values across changes',()=>{
 const previous={hours:[hour(HOUR,{amount:null})]},current={hours:[hour(HOUR,{amount:0})]};
 const [change]=compareForecasts(previous,current,1200);
 assert.equal(change.before.amount,null);assert.equal(change.after.amount,0);assert.deepEqual(compareForecasts(previous,current,HOUR),[]);
});
test('Swedish display preserves point keys, request precision and Stockholm clock',()=>{
 const point={name:'Uppsala',lat:59.8586,lon:17.6389},url=forecastURL(point);
 try{
  setLanguage('sv');assert.equal(value(2.4),'2,4');assert.equal(value(null),'—');
  assert.equal(describeWeather({code:48}),'Underkyld dimma');assert.match(stamp(0),/tor.*01:00/);
  assert.equal(pointKey(point),'59.8586,17.6389');assert.equal(forecastURL(point),url);
 }finally{setLanguage('en');}
 assert.equal(value(2.4),'2.4');
});
