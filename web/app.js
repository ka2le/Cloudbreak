import {language,t,setLanguage,translatePage} from './language.js';
import {hourOnDate,amountType,HOUR,freshNowcast,weatherDetail,nowSeconds,finite,value,time,dateLabel,stamp,dayKey,dayStart,isoWeek,pointKey,validPoint,forecastURL,parseForecast,hourlyBuckets,dailyBuckets,solarEvents,weatherType,describeWeather,forecastFreshness,compareForecasts} from './weather.js';
import {loadLanguage,saveLanguage,loadBook,saveBook,selectedPoint,exportBook,parseBackup,mergeBooks,fetchJSON,loadForecast,saveSnapshot,snapshots,onStorageWarning} from './storage.js';
import {icon,hydrateIcons,weatherIcon} from './icons.js';
import {Radar} from './radar.js';
import {PullRefreshGesture} from './weather.js';
const $=id=>document.getElementById(id);
const escape=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
setLanguage(loadLanguage());
function displayPoint(){
 const p=selectedPoint(book);
 return book.selected==='current'?{...p,name:t('Current location','Aktuell plats')}:p;
}
let book=loadBook(),point=displayPoint(),forecast=null,forecastError=null,forecastLoading=false,forecastController;
let scale='hour',view='forecast',buckets=[],solar=[],cell=76,selected=null,offsets={hour:0,day:0},initialPosition=true;
let lastViewport=0,referenceHour=null;
let renderedScale='hour';
const viewOffsets={forecast:0,radar:0};
let queryTimer,searchController,searchSequence=0,searchResults=[],searchMessage='',editing=null,locationGeneration=0,locating=false,locationError=null,undoDelete=null;
let incomingBackup=null,lastHour=Math.floor(nowSeconds()/HOUR),lastVisible=document.visibilityState==='visible',fullscreenIssue=null;
const radar=new Radar((symbolsChanged)=>{
 if(symbolsChanged&&view==='forecast')renderCharts();
 if($('settings').open)renderSources();
});
let overlayBackPending=false,sheetExpanded=false;
function rememberOverlay(kind){
 if(overlayBackPending)return;
 const next={cloudbreakOverlay:location.pathname,kind};
 if(history.state?.cloudbreakOverlay===location.pathname)history.replaceState(next,'');else history.pushState(next,'');
}
function forgetOverlay(){
 if($('settings').open||!$('places').hidden||overlayBackPending||history.state?.cloudbreakOverlay!==location.pathname)return;
 overlayBackPending=true;history.back();
}
window.addEventListener('popstate',event=>{
 if(overlayBackPending){overlayBackPending=false;const kind=$('settings').open?'settings':!$('places').hidden?'places':null;if(kind)rememberOverlay(kind);return;}
 if($('settings').open){dismissSettings();return;}
 if(!$('places').hidden){dismissPlaces();if(!$('places').hidden)rememberOverlay('places');return;}
 if(event.state?.cloudbreakOverlay===location.pathname){if(event.state.kind==='settings')openSettings();else openPlaces();}
});
onStorageWarning(message=>notice('storage-notice',message));
hydrateIcons();
function notice(id,message){const el=$(id);el.textContent=message||'';el.hidden=!message;}
function persist(){saveBook(book);}
function updateHeader(){ $('settings-point').textContent=point.name;$('place-name').textContent=point.name;$('week').textContent='V'+isoWeek(nowSeconds());$('week').hidden=view!=='forecast';document.querySelector('.scale').hidden=view!=='forecast';$('hour').setAttribute('aria-pressed',scale==='hour');$('day').setAttribute('aria-pressed',scale==='day'); }
function renderLocationStatus(){
 const el=$('location-notice');el.replaceChildren();
 if(!$('places').hidden){el.hidden=true;return;}
 const old=book.selected==='current'&&nowSeconds()-(book.current?.fixed||0)>900;
 if(!locationError&&!locating&&!old){el.hidden=true;return;}
 el.hidden=false;
 const message=locationError?locationError():locating?t('Finding your location…','Söker efter din plats…'):t('Last location fix · ','Senaste position · ')+stamp(book.current?.fixed);
 el.append(document.createTextNode(message));
 if(!locating){const action=document.createElement('button');action.className='text-action';action.textContent=locationError?t('Places / retry','Platser / försök igen'):t('Update location','Uppdatera plats');action.onclick=locationError?openPlaces:currentLocation;el.append(action);}
}
function updateForecastNotice(){
 const state=forecastFreshness(forecast);
 const saved=forecast&&!navigator.onLine?t('Offline · showing your saved forecast.','Offline · visar din sparade prognos.'):forecast&&forecastError?t('Saved forecast. Could not refresh.','Sparad prognos. Uppdateringen misslyckades.'):state==='stale'?t('Saved forecast is old or outside its valid horizon. Refresh when online.','Den sparade prognosen är gammal eller har gått ut. Uppdatera när du är online.'):null;
 notice('forecast-notice',saved);
 if(saved){
  const button=document.createElement('button');button.className='text-action';
  button.textContent=t('Data sources','Datakällor');
  button.onclick=()=>openSettings('sources');$('forecast-notice').append(button);
 }
}
function renderEmptyForecast(){
 const empty=$('empty-forecast');empty.hidden=false;$('charts').hidden=true;
 if(!forecastError||forecastLoading){empty.textContent=t('Loading forecast…','Hämtar prognos…');return;}
 const message=document.createElement('p');
 message.textContent=t('Forecast unavailable. Check your connection, then retry.','Prognosen saknas. Kontrollera anslutningen och försök igen.');
 const retry=document.createElement('button');retry.className='text-action';retry.textContent=t('Retry forecast','Hämta prognosen igen');retry.onclick=loadWeather;
 empty.replaceChildren(message,retry);
}
async function loadWeather(){
 if(forecastLoading||document.hidden)return;
 radar.loadNowcast();
 const key=pointKey(point),url=forecastURL(point);const controller=new AbortController();forecastController=controller;forecastLoading=true;
 $('refresh').setAttribute('aria-busy','true');
 if(!forecast){forecast=loadForecast(url,parseForecast);if(forecast){solar=solarEvents(forecast,point);renderCharts();}}
 if(!forecast)renderEmptyForecast();
 try{
  const result=await fetchJSON(url,{ttl:1800,validate:parseForecast,signal:controller.signal});
  if(controller.signal.aborted||key!==pointKey(point))return;
  const changed=!forecast||forecast.fetched!==result.data.fetched;
  forecast=result.data;forecast.url=url;forecastError=null;
  if(changed||!buckets.length){solar=solarEvents(forecast,point);saveSnapshot(point,forecast);if(view==='forecast')renderCharts();}
 }catch(e){if(controller.signal.aborted)return;forecastError=e.message;
 }finally{if(forecastController===controller){forecastLoading=false;if(!forecast)renderEmptyForecast();$('refresh').setAttribute('aria-busy','false');updateForecastNotice();if($('settings').open)renderSources();}}
}
function cancelForecast(){forecastController?.abort();forecastController=null;forecastLoading=false;$('refresh').setAttribute('aria-busy','false');}
function selectPlace(id,{close=true}={}) {
 locationGeneration++;locating=false;locationError=null;
 const before=pointKey(point);book.selected=id;point=displayPoint();persist();updateHeader();renderLocationStatus();
 if(before!==pointKey(point)){
  cancelForecast();forecast=null;forecastError=null;selected=null;initialPosition=true;offsets={hour:0,day:0};solar=[];buckets=[];
  $('charts').hidden=true;$('empty-forecast').hidden=false;$('empty-forecast').textContent=t('Loading forecast…','Hämtar prognos…');notice('forecast-notice',null);
  radar.setPoint(point);loadWeather();
 }else radar.setPoint(point);
 if(close){closePlaces();$('place-toggle').focus({preventScroll:true});}else renderPlaces();
}
function switchScale(next){if(scale===next)return;
 if(scale==='hour'){
  const {scrollLeft:left,clientWidth:width}=$('rain-scroll');
  const visible=selected!==null&&selected*cell<left+width&&(selected+1)*cell>left;
  const index=visible?selected:Math.min(buckets.length-1,Math.floor(left/cell)+1);
  referenceHour=buckets[index]?.start??nowSeconds();
 }offsets[scale]=$('rain-scroll').scrollLeft/cell;const target=offsets[next];scale=next;selected=null;initialPosition=false;updateHeader();renderCharts();syncScroll(target*cell);}
function switchView(next){
 if(next===view)return;
 viewOffsets[view]=window.scrollY;view=next;
 $('forecast-view').hidden=view!=='forecast';$('radar-view').hidden=view!=='radar';$('forecast-tab').setAttribute('aria-pressed',view==='forecast');$('radar-tab').setAttribute('aria-pressed',view==='radar');
 closePlaces();$('tooltip').hidden=true;updateHeader();
 if(view==='forecast'){renderCharts();renderDayContext();}
 radar.show(view==='radar');window.scrollTo({top:viewOffsets[view],behavior:'instant'});
}
function highlights(height){const now=nowSeconds();return buckets.map((b,i)=>{const current=scale==='hour'&&now>=b.start&&now<b.end,chosen=selected===i;return `${current?`<rect class="now-highlight" x="${i*cell+2}" y="0" width="${cell-4}" height="${height}" rx="12"/>`:''}${chosen?`<rect class="selection-highlight" x="${i*cell+2}" y="0" width="${cell-4}" height="${height}" rx="12"/>`:''}`;}).join('');}
function pathFor(key,y){let drawing=false;return buckets.map((b,i)=>{if(!finite(b[key])){drawing=false;return '';}const prefix=drawing?'L':'M';drawing=true;return `${prefix}${i*cell+cell/2},${y(b[key])}`;}).join(' ');}
function partial(b,key){return b.partial[key]?'*':'';}
function text(x,y,label,cls=''){return `<text x="${x}" y="${y}" text-anchor="middle"${cls?` class="${cls}"`:''}>${escape(label)}</text>`;}
function svg(width,height,body){return `<svg class="chart-svg" width="${width}" height="${height}" viewBox="0 0 ${width} ${height}" aria-hidden="true">${body}</svg>`;}
function renderCharts(){
 if(!forecast||view!=='forecast')return;
 const previous=$('rain-scroll').scrollLeft;
 const keepInView=selected!==null&&selected*cell<previous+lastViewport&&(selected+1)*cell>previous;
 const previousFirst=buckets[0]?.start,selectedStart=selected===null?null:buckets[selected]?.start,previousCell=cell;
 const now=Math.floor(nowSeconds()/HOUR)*HOUR;
 const end=Math.min(forecast.hours.at(-1).t,now+72*HOUR);
 const first=Math.max(forecast.hours[0].t,dayStart(dayKey(now))-HOUR);
 buckets=scale==='hour'?hourlyBuckets(forecast,first,end,radar.nowcast):dailyBuckets(forecast,dayKey(now),end,radar.nowcast);
 for(const b of buckets)b.date=dateLabel(b.start);
 if(selectedStart!==null){const index=buckets.findIndex(b=>b.start===selectedStart);selected=index<0?null:index;}
 if(!buckets.length){$('charts').hidden=true;$('empty-forecast').hidden=false;$('empty-forecast').textContent=t('Saved forecast has no hours in this time range. Refresh when online.','Den sparade prognosen saknar timmar i intervallet. Uppdatera när du är online.');return;}
 $('charts').hidden=false;$('empty-forecast').hidden=true;
 const viewport=$('rain-scroll').clientWidth;
 const columns=Math.max(1,Math.round(viewport/60));
 const days=Math.max(1,Math.min(buckets.length,Math.floor(viewport/100)));
 cell=scale==='hour'?Math.max(54,Math.floor(viewport/columns)):Math.max(100,Math.floor(viewport/days));
 $('day-context').style.width=cell+'px';
 const width=buckets.length*cell;
 const focusedColumn=$('rain-chart').contains(document.activeElement)?document.activeElement.dataset.index:null;
 $('chance-unit').textContent=scale==='day'?t('Max/h, %','Max/tim, %'):t('Chance, %','Sannolikhet, %');$('midday-key').hidden=scale!=='day';$('wind-key').textContent=scale==='day'?t('Mean / max gust · m/s','Medel / maxby · m/s'):t('Speed / gust · m/s','Hastighet / byvind · m/s');
 $('temperature-key').textContent=scale==='day'?'°C · min / max':'°C';
 $('rain-scroll').setAttribute('aria-label',t((scale==='day'?'Daily':'Hourly')+' precipitation, swipe or use left and right arrow keys to browse',(scale==='day'?'Daglig nederbörd':'Nederbörd per timme')+', svep eller använd vänster och höger piltangent'));
 const row=document.createElement('div');row.className='hours-row';row.style.width=width+'px';
 for(const [i,b]of buckets.entries()){
  const btn=document.createElement('button');btn.className='hour-cell'+(scale==='hour'&&nowSeconds()>=b.start&&nowSeconds()<b.end?' now':'')+(selected===i?' selected':'');btn.style.width=cell+'px';btn.dataset.index=i;
  btn.innerHTML=`<span class="column-day">${scale==='day'||time(b.start)==='00:00'?escape(b.date.split(' ')[0]):''}</span><span class="time">${scale==='hour'?time(b.start):escape(b.date.split(' ').slice(1).join(' '))}</span>${weatherIcon(b)}`;
  const temperature=value(b.temperature)+(scale==='day'?t(' to ',' till ')+value(b.high):'');
  const direction=finite(b.direction)?t('from ','från ')+value(b.direction,0)+'°':t('direction unavailable','riktning saknas');
  btn.setAttribute('aria-label',stamp(b.start)+', '+describeWeather(b)+'. '+weatherDetail(b)+'. '+t(
    `Precipitation ${value(b.amount)} millimetres${partial(b,'amount')?' partial':''}, ${value(b.probability,0)} percent${scale==='day'?' maximum hourly chance':''}. Temperature ${temperature} degrees. Wind ${value(b.wind)} ${direction}, gusts ${value(b.gust)} metres per second. Inspect.`,
    `Nederbörd ${value(b.amount)} millimeter${partial(b,'amount')?' ofullständigt':''}, ${value(b.probability,0)} procent${scale==='day'?' högsta sannolikhet per timme':''}. Temperatur ${temperature} grader. Vind ${value(b.wind)} ${direction}, byvind ${value(b.gust)} meter per sekund. Visa detaljer.`
  ));
  btn.onclick=e=>{if(e.target.closest('.weather-icon')){showTooltip(e.target.closest('.weather-icon'),describeWeather(b));return;}selected=selected===i?null:i;renderHighlights();if(selected===null)$('inspection').hidden=true;else showInspection(i);};
  btn.onkeydown=e=>{if(e.key==='ArrowRight'||e.key==='ArrowLeft'){e.preventDefault();const n=Math.max(0,Math.min(buckets.length-1,i+(e.key==='ArrowRight'?1:-1)));row.children[n].focus({preventScroll:true});ensureColumn(n);}};
  row.append(btn);
 }
 const rainHeight=184,base=154;
 const maxAmount=Math.max(2,Math.ceil(Math.max(0,...buckets.map(b=>b.amount).filter(finite))));
 const maxBar=102;
 let rainBody=`<line class="grid-line" x1="0" y1="92" x2="${width}" y2="92" opacity=".5" stroke-dasharray="3 5"/>`;
 rainBody+=`<line class="grid-line" x1="0" y1="${base}" x2="${width}" y2="${base}"/>`;
 let amountBody='',chanceBody=`<path class="chance-line" d="${pathFor('probability',v=>base-v/100*124)}"/>`;
 for(const [i,b]of buckets.entries()){
  const x=i*cell+cell/2;
  if(finite(b.probability)){const y=base-b.probability/100*124;chanceBody+=`<circle cx="${x}" cy="${y}" r="4.5" fill="#161f24"/><circle cx="${x}" cy="${y}" r="3" fill="#cbd5de"/>`+text(x,y-11,value(b.probability,0)+partial(b,'probability')+'%');}
  else chanceBody+=text(x,18,'—','quiet-text');
  if(finite(b.amount)){const h=b.amount>0?Math.max(2,b.amount/maxAmount*maxBar):0;amountBody+=`<rect class="amount-bar" x="${x-cell*.18}" y="${base-h}" width="${cell*.36}" height="${h}" rx="3"/>`+text(x,base+22,(b.amount===0?'0':value(b.amount))+partial(b,'amount'),'amount-value');}
  else amountBody+=text(x,base+22,'—','amount-value');
 }
 rainBody+=amountBody+chanceBody;
 const plot=document.createElement('div');plot.className='rain-chart';plot.innerHTML=svg(width,rainHeight,rainBody);plot.style.width=width+'px';
 let previousMarker=-Infinity;
 for(const event of solar){const i=buckets.findIndex(b=>event.t>=b.start&&event.t<b.end);if(i<0)continue;const b=buckets[i],position=i+(event.t-b.start)/(b.end-b.start),actualX=position*cell;
  const desiredX=scale==='day'?(i+(event.kind==='sunrise'?.16:.84))*cell:Math.round(position)*cell;
  const x=Math.max(16,Math.min(width-16,scale==='day'?desiredX:Math.max(desiredX,previousMarker+34)));previousMarker=x;
  const sample=x/cell-.5,left=Math.max(0,Math.min(buckets.length-1,Math.floor(sample))),right=Math.max(0,Math.min(buckets.length-1,Math.ceil(sample)));
  const a=buckets[left].probability,bChance=buckets[right].probability;
  const localChance=finite(a)&&finite(bChance)?a+(bChance-a)*(sample-Math.floor(sample)):finite(a)?a:bChance;
  const y=scale==='day'?(event.kind==='dusk'?(localChance>25?108:80):30):finite(localChance)&&localChance<40?38:110;
  const guide=document.createElementNS('http://www.w3.org/2000/svg','line');guide.setAttribute('class','solar-guide '+event.kind);
  for(const [key,value]of Object.entries({x1:actualX,x2:actualX,y1:30,y2:base}))guide.setAttribute(key,value);plot.querySelector('svg').append(guide);
  const button=document.createElement('button');button.className='solar-marker '+event.kind;button.style.left=x+'px';button.style.top=y+'px';button.dataset.x=x;button.dataset.eventX=actualX;
  const label=event.kind==='dusk'?t('Calculated civil dusk','Beräknad borgerlig skymning'):event.kind==='sunrise'?t('Sunrise','Soluppgång'):t('Sunset','Solnedgång');button.setAttribute('aria-label',`${label} ${stamp(event.t)}`);button.innerHTML=`<span>${time(event.t)}</span>${icon(event.kind)}`;
  button.onclick=()=>showTooltip(button,`${label} ${time(event.t)}${event.kind==='dusk'?t(' · Sun 6° below horizon',' · Solen 6° under horisonten'):''}`);
  plot.append(button);
 }
 const columnBackgrounds=document.createElement('div');columnBackgrounds.className='precip-backgrounds';columnBackgrounds.innerHTML=svg(width,94+rainHeight,highlights(94+rainHeight));
 $('rain-chart').replaceChildren(columnBackgrounds,row,plot);$('rain-chart').style.width=width+'px';
 const temps=buckets.flatMap(b=>[b.temperature,b.high]).filter(finite);const low=Math.floor(temps.length?Math.min(...temps)-2:-2),high=Math.max(low+6,Math.ceil(temps.length?Math.max(...temps)+2:2));
 const yTemp=v=>90-(v-low)/(high-low)*64;
 let tempBody=highlights(112);
 for(let i=1;i<buckets.length;i++){
  const a=buckets[i-1],b=buckets[i];if(!finite(a.temperature)||!finite(b.temperature)||scale==='day'&&(!finite(a.high)||!finite(b.high)))continue;
  const x1=(i-.5)*cell,x2=(i+.5)*cell,top1=scale==='day'?yTemp(a.high):yTemp(a.temperature),top2=scale==='day'?yTemp(b.high):yTemp(b.temperature),bottom1=scale==='day'?yTemp(a.temperature):90,bottom2=scale==='day'?yTemp(b.temperature):90;
  tempBody+=`<path d="M${x1} ${bottom1}V${top1}L${x2} ${top2}V${bottom2}Z" fill="#4da3e3" opacity=".08"/>`;
 }
 if(scale==='day')tempBody+=`<path class="temp-line" d="${pathFor('high',yTemp)}"/>`;
 tempBody+=`<path class="temp-line ${scale==='day'?'low-line':''}" d="${pathFor('temperature',yTemp)}"/>`;
 for(const [i,b]of buckets.entries()){const x=i*cell+cell/2;
  if(finite(b.temperature)){const y=yTemp(b.temperature);tempBody+=`<circle cx="${x}" cy="${y}" r="2.5" fill="${scale==='day'?'#849fb3':'#9fd5f5'}"/>`+text(x,scale==='day'?y+18:y-10,value(b.temperature,0)+partial(b,'temperature'),'temp-value');}else tempBody+=text(x,80,'—','temp-value');
  if(scale==='day'&&finite(b.high)){const y=yTemp(b.high);tempBody+=`<circle cx="${x}" cy="${y}" r="2.5" fill="#9fd5f5"/>`+text(x,y-10,value(b.high,0)+partial(b,'temperature'),'temp-value');}
 }
 $('temperature-chart').innerHTML=svg(width,112,tempBody);$('temperature-chart').style.width=width+'px';
 let windBody=highlights(78);
 for(const [i,b]of buckets.entries()){const x=i*cell+cell/2;
  if(finite(b.direction))windBody+=`<g transform="translate(${x} 12) rotate(${b.direction+180})" fill="#f1f6fa"><path d="M0 -10 7 9 0 4 -7 9Z"/></g>`;
  else windBody+=text(x,17,'—','quiet-text');
  windBody+=text(x,45,value(b.wind)+partial(b,'wind'),'wind-speed')+text(x,69,value(b.gust)+partial(b,'gust'),'quiet-text');
 }
 $('wind-chart').innerHTML=svg(width,78,windBody);$('wind-chart').style.width=width+'px';
 if(initialPosition){initialPosition=false;syncScroll(scale==='hour'?Math.max(0,Math.floor((now-first)/HOUR)-1)*cell:0);}
 else if(scale==='hour'&&renderedScale===scale&&previousFirst!==undefined&&previousFirst!==first)syncScroll(Math.max(0,previous/previousCell+(previousFirst-first)/HOUR)*cell);
 else syncScroll(renderedScale===scale?previous/previousCell*cell:previous);
 if(lastViewport!==viewport&&keepInView&&selected!==null)ensureColumn(selected);
 lastViewport=viewport;
 renderedScale=scale;
 if(focusedColumn!=null)row.children[focusedColumn]?.focus({preventScroll:true});
 $('partial-day').hidden=scale!=='day'||!buckets.some(b=>Object.values(b.partial).some(Boolean));
 $('inspection').hidden=selected===null;if(selected!==null&&buckets[selected])showInspection(selected);
 renderDayContext();updateForecastNotice();updateVisibleSnow();
}
function renderHighlights(){
 for(const id of ['rain-chart','temperature-chart','wind-chart']){
  const root=$(id);root.querySelectorAll('.selection-highlight').forEach(el=>el.remove());
  const svg=root.querySelector('svg.chart-svg');if(svg&&selected!==null){const rect=document.createElementNS('http://www.w3.org/2000/svg','rect');for(const [k,v]of Object.entries({class:'selection-highlight',x:selected*cell+2,y:0,width:cell-4,height:svg.viewBox.baseVal.height,rx:12}))rect.setAttribute(k,v);svg.prepend(rect);}
 }
 for(const [i,el]of [...$('rain-chart').querySelectorAll('.hour-cell')].entries())el.classList.toggle('selected',i===selected);
}
function showInspection(i){
 const b=buckets[i];if(!b)return;
 const el=$('inspection');el.hidden=false;
 const daily=scale==='day',period=daily?dateLabel(b.start):stamp(b.start)+'–'+time(b.end);
 const coverage=daily?' · '+value(b.coverage*100,0)+t('% coverage',' % täckning'):'';
 const summary=document.createElement('p'),interval=document.createElement('strong');
 interval.textContent=period+(daily&&Object.values(b.partial).some(Boolean)?t(' · Partial day',' · Del av dygnet'):'');
 summary.append(interval);
 if(daily){
  const open=document.createElement('button');
  open.textContent=t('Hours','Timmar');
  open.setAttribute('aria-label',t('Show hours for ','Visa timmar för ')+period);
  open.onclick=()=>{
   const date=dayKey(b.start),reference=referenceHour??nowSeconds();
   switchScale('hour');
   const target=hourOnDate(buckets,date,reference);
   if(!target)return;
   selected=buckets.indexOf(target);
   syncScroll(Math.max(0,selected-1)*cell);
   renderHighlights();showInspection(selected);
   $('rain-chart').querySelectorAll('.hour-cell')[selected]?.focus({preventScroll:true});
  };
  summary.append(open);
 }
 const quantity=document.createElement('p');
 const phase=amountType(b);
 quantity.textContent=(phase?phase+' · ':'')+(finite(b.amount)?value(b.amount)+t(' mm water equivalent',' mm vattenekvivalent')+' · ':'')+value(b.probability,0)+'%'+(daily?t(' max/h',' max/tim'):'')+coverage;
 const detail=document.createElement('p');detail.className='quiet';
 detail.textContent=(daily?t('Noon symbol · ','Symbol kl. 12 · '):'')+weatherDetail(b);
 el.replaceChildren(summary,quantity,detail);
}
let syncing=false;
function syncScroll(left,source){if(syncing)return;syncing=true;for(const id of ['rain-scroll','temperature-scroll','wind-scroll'])if($(id)!==source)$(id).scrollLeft=left;syncing=false;offsets[scale]=left/cell;renderDayContext();updateVisibleSnow();}
for(const id of ['rain-scroll','temperature-scroll','wind-scroll']){
 const el=$(id);el.addEventListener('scroll',()=>syncScroll(el.scrollLeft,el),{passive:true});
 el.addEventListener('keydown',e=>{if(e.target!==el)return;if(e.key==='ArrowLeft'||e.key==='ArrowRight'){e.preventDefault();syncScroll(el.scrollLeft+(e.key==='ArrowRight'?cell:-cell));}if(e.key==='Home'){e.preventDefault();goNow();}});
 let down=null;
 el.addEventListener('pointerdown',e=>{
  if(e.button===0)down={x:e.clientX,y:e.clientY,scroll:el.scrollLeft,id:e.pointerId};
 });
 el.addEventListener('pointermove',e=>{
  if(e.pointerType!=='mouse'||e.buttons!==1||down?.id!==e.pointerId||el.scrollWidth<=el.clientWidth)return;
  const delta=down.x-e.clientX;
  if(!down.dragging&&Math.abs(delta)<=8)return;
  if(!down.dragging){down.dragging=true;el.setPointerCapture(e.pointerId);el.classList.add('panning');}
  syncScroll(down.scroll+delta);
 });
 el.addEventListener('pointercancel',()=>{down=null;el.classList.remove('panning');});
 el.addEventListener('pointerup',e=>{
  if(down?.dragging){el.classList.remove('panning');down=null;return;}
  if(e.target.closest('button')||!down||Math.hypot(e.clientX-down.x,e.clientY-down.y)>8||Math.abs(el.scrollLeft-down.scroll)>5)return;
  const index=Math.floor((e.clientX-el.getBoundingClientRect().left+el.scrollLeft)/cell);if(buckets[index]){
   const y=el.getBoundingClientRect().top;
   selected=selected===index?null:index;
   renderHighlights();
   if(selected===null)$('inspection').hidden=true;else showInspection(selected);
   if(id!=='rain-scroll')window.scrollBy(0,el.getBoundingClientRect().top-y);
  }
 });
}
function renderDayContext(){
 if(!buckets.length)return;
 const scroller=$('rain-scroll'),edge=scroller.scrollLeft+scroller.clientWidth;
 // Keep an event's clock readable at the viewport edge without moving its true-time guide.
 for(const marker of scroller.querySelectorAll('.solar-marker')){
  const actual=Number(marker.dataset.eventX);
  marker.hidden=actual<scroller.scrollLeft||actual>=edge;
  if(!marker.hidden)marker.style.left=Math.max(scroller.scrollLeft+17,Math.min(edge-17,Number(marker.dataset.x)))+'px';
 }
 const left=$('rain-scroll').scrollLeft,i=Math.max(0,Math.min(buckets.length-1,Math.floor(left/cell)));
 const label=$('day-context');label.hidden=scale==='day';
 if(label.hidden)return;
 const day=buckets[i].date;
 label.textContent=day.split(' ')[0];
 const next=buckets.findIndex((b,index)=>index>i&&b.date!==day);
 label.style.transform='translateX('+(next<0?0:Math.min(0,next*cell-left-cell))+'px)';
}
function updateVisibleSnow(){
 if(!buckets.length)return;
 const el=$('rain-scroll'),left=Math.floor(el.scrollLeft/cell),right=Math.ceil((el.scrollLeft+el.clientWidth)/cell);
 const snow=buckets.slice(left,right).some(b=>b.hasSnow||b.snow>0||['snow','mixed'].includes(weatherType(b))||[71,73,75,77,85,86].includes(b.code));
 $('amount-unit').textContent=(snow?t('Snow','Snö'):t('Rain','Regn'))+', mm';
}
function ensureColumn(i){const el=$('rain-scroll');if(i*cell<el.scrollLeft)syncScroll(i*cell);else if((i+1)*cell>el.scrollLeft+el.clientWidth)syncScroll((i+1)*cell-el.clientWidth);}
function browseDay(direction){const i=Math.min(buckets.length-1,Math.floor($('rain-scroll').scrollLeft/cell)),key=dayKey(buckets[i].start);let target;
 if(direction>0)target=buckets.findIndex(b=>dayKey(b.start)>key);
 else {const earlier=buckets.filter(b=>dayKey(b.start)<key);target=earlier.length?buckets.findIndex(b=>dayKey(b.start)===dayKey(earlier.at(-1).start)):0;}
 if(target>=0)syncScroll(target*cell);
}
function goNow(){selected=null;if(view==='radar')switchView('forecast');const now=nowSeconds(),i=buckets.findIndex(b=>now>=b.start&&now<b.end);syncScroll(Math.max(0,i-(scale==='hour'?1:0))*cell);renderHighlights();$('inspection').hidden=true;viewOffsets.forecast=0;window.scrollTo({top:0,behavior:'instant'});}
function showTooltip(anchor,message){const tip=$('tooltip');(anchor.closest('dialog')||document.body).append(tip);tip.textContent=message;tip.hidden=false;const r=anchor.getBoundingClientRect(),t=tip.getBoundingClientRect();tip.style.left=Math.max(8,Math.min(window.innerWidth-t.width-8,r.left+r.width/2-t.width/2))+'px';tip.style.top=(r.top>=t.height+12?r.top-t.height-6:r.bottom+6)+'px';}
document.addEventListener('pointerdown',()=>{$('tooltip').hidden=true;},{capture:true});
document.addEventListener('keydown',e=>{if(e.defaultPrevented)return;if(e.key==='Escape'){$('tooltip').hidden=true;if(!$('places').hidden){e.preventDefault();dismissPlaces();}}if(e.shiftKey&&!e.ctrlKey&&!e.altKey&&!e.metaKey&&e.key.toLowerCase()==='f'&&!e.target.closest('input,textarea,[contenteditable=true]')){e.preventDefault();toggleFullscreen();}});
function positionPlaces(){const anchor=$('place-toggle').getBoundingClientRect();$('places').style.top=anchor.bottom+window.scrollY+'px';$('places').style.left=Math.max(16,Math.min(anchor.left,window.innerWidth-$('places').offsetWidth-16))+window.scrollX+'px';}
$('places-back').onclick=()=>dismissPlaces();
function openPlaces(){$('places-back').hidden=!placeCaller;$('places').hidden=false;rememberOverlay('places');$('place-toggle').setAttribute('aria-expanded','true');$('place-search').value=book.query;renderPlaces();positionPlaces();$('places').focus({preventScroll:true});if(book.query.trim().length>=2)searchPlaces(book.query);}
function closePlaces(restore=false){const caller=restore?placeCaller:null;placeCaller=null;$('places').hidden=true;$('place-toggle').setAttribute('aria-expanded','false');editing=null;clearTimeout(queryTimer);searchController?.abort();searchSequence++;book.query='';searchResults=[];searchMessage='';$('place-search').value='';persist();renderLocationStatus();if(caller)showSheet(caller.name,caller);else forgetOverlay();}
function finishPlaceName(){const id=editing;editing=null;renderPlaces();focusPlace(id,'rename')?.focus({preventScroll:true});}
function dismissPlaces(){if(editing!==null){finishPlaceName();return;}closePlaces(true);if(!$('settings').open)$('place-toggle').focus({preventScroll:true});}
function focusPlace(id,action='select'){return $('saved-places').querySelector(`[data-place-id="${CSS.escape(id)}"][data-place-action="${action}"]`);}
function renderPlaces(){
 if(undoDelete&&!$('place-undo').hidden){
  const removed=undoDelete.place;
  if(book.places.some(p=>p.id===removed.id||pointKey(p)===pointKey(removed))||book.places.length>=100){
    undoDelete=null;$('place-undo').hidden=true;
  }else{
    $('place-undo').firstChild.textContent=t(removed.name+' removed. ','Tog bort '+removed.name+'. ');
    $('place-undo').querySelector('button').textContent=t('Undo','Ångra');
  }
 }
 $('place-search-clear').hidden=!book.query;
 const root=$('saved-places'),active=root.contains(document.activeElement)?document.activeElement:null,focused=active?.dataset.placeId,action=active?.dataset.placeAction,scroll=$('places').scrollTop;root.replaceChildren();$('locating').textContent=locating?t('Finding…','Söker…'):'';
 const all=[...book.places].sort((a,b)=>(b.id===book.favourite?1:0)-(a.id===book.favourite?1:0));
 const query=book.query.trim().toLocaleLowerCase();
 $('current-location').setAttribute('aria-current',book.selected==='current');
 for(const p of all.filter(p=>!query||p.id===book.favourite||p.name.toLocaleLowerCase().includes(query)||p.detail?.toLocaleLowerCase().includes(query)||editing===p.id)){
  const row=document.createElement('div');row.className='saved-row';
  if(editing===p.id){row.classList.add('editing');const field=document.createElement('label');field.className='place-name-field';const label=document.createElement('span');label.textContent=t('Place name','Platsnamn');field.append(label);const input=document.createElement('input');input.value=book.drafts[p.id]??p.name;input.maxLength=60;input.setAttribute('aria-label',t('Name for ','Namn på ')+p.name);input.dataset.placeId=p.id;input.dataset.placeAction='name';
   input.oninput=()=>{book.drafts[p.id]=input.value;done.disabled=!input.value.trim();input.setAttribute('aria-invalid',!input.value.trim());if(input.value.trim()){p.name=input.value.trim();if(book.selected===p.id){point=displayPoint();updateHeader();radar.point=point;radar.draw();}}persist();};
   const finish=finishPlaceName;
   input.onkeydown=e=>{if(e.key==='Enter'&&input.value.trim()||e.key==='Escape'){e.preventDefault();finish();}};
   field.append(input);row.append(field);const done=document.createElement('button');done.className='text-action';done.setAttribute('aria-label',t('Done renaming','Klar med namnbyte'));done.textContent=t('Done','Klar');done.disabled=!input.value.trim();input.setAttribute('aria-invalid',!input.value.trim());done.onclick=finish;done.dataset.placeId=p.id;done.dataset.placeAction='done';field.append(done);
  }else{
   const peers=book.places.filter(q=>q.name.trim().toLowerCase()===p.name.trim().toLowerCase());
   const coords=peers.some(q=>q.id!==p.id&&q.detail===p.detail);
   const detail=[p.detail,coords?p.lat.toFixed(4)+', '+p.lon.toFixed(4):null].filter(Boolean).join(' · ');
   const select=document.createElement('button');select.className='select-place';select.dataset.placeId=p.id;select.dataset.placeAction='select';select.setAttribute('aria-current',book.selected===p.id);select.innerHTML=`<span>${escape(p.name)}${detail?`<small>${escape(detail)}</small>`:''}</span>`;select.onclick=()=>selectPlace(p.id);row.append(select);
   const actions=document.createElement('div');actions.className='place-actions';
   const star=document.createElement('button');star.className='icon-button';star.dataset.placeId=p.id;star.dataset.placeAction='favourite';star.setAttribute('aria-label',t('Favourite ','Gör till favorit: ')+p.name);star.setAttribute('aria-pressed',book.favourite===p.id);star.innerHTML=icon('star');star.onclick=()=>{if(undoDelete)undoDelete.favourite=false;book.favourite=p.id;persist();renderPlaces();};actions.append(star);
   const edit=document.createElement('button');edit.className='icon-button';edit.dataset.placeId=p.id;edit.dataset.placeAction='rename';edit.setAttribute('aria-label',t('Rename ','Redigera ')+p.name);edit.innerHTML=icon('edit');edit.onclick=()=>{editing=p.id;renderPlaces();const input=focusPlace(p.id,'name');input?.focus({preventScroll:true});input?.select();};actions.append(edit);row.append(actions);
  }
  if(editing===p.id&&book.places.length>1){const del=document.createElement('button');del.className='text-action delete-place';del.setAttribute('aria-label',t('Delete ','Ta bort ')+p.name);del.textContent=t('Delete place','Ta bort plats');del.onclick=()=>deletePlace(p.id);row.append(del);}
  root.append(row);
 }
 notice('location-error',locationError?.());
 renderLocationStatus();
 renderSearchResults();
 if(focused)focusPlace(focused,action)?.focus({preventScroll:true});
 $('places').scrollTop=scroll;
}
function deletePlace(id){const index=book.places.findIndex(p=>p.id===id);if(index<0||book.places.length===1)return;const removed=book.places[index];undoDelete={place:removed,index,favourite:book.favourite===id,selected:book.selected===id,draft:book.drafts[id]};book.places.splice(index,1);if(book.favourite===id||!book.favourite)book.favourite=book.places[0].id;delete book.drafts[id];editing=null;
 if(book.selected===id){book.selected=book.favourite||book.places[0].id;selectPlace(book.selected,{close:false});}persist();renderPlaces();
 $('place-undo').hidden=false;$('place-undo').replaceChildren(document.createTextNode(t(removed.name+' removed. ','Tog bort '+removed.name+'. ')));const undo=document.createElement('button');undo.textContent=t('Undo','Ångra');undo.className='text-action';undo.onclick=()=>{if(!undoDelete)return;const v=undoDelete;book.places.splice(v.index,0,v.place);if(v.favourite)book.favourite=v.place.id;if(v.draft!==undefined)book.drafts[v.place.id]=v.draft;undoDelete=null;$('place-undo').hidden=true;persist();renderPlaces();focusPlace(v.place.id,'rename')?.focus({preventScroll:true});};$('place-undo').append(undo);undo.focus();
}
async function searchPlaces(query){
 clearTimeout(queryTimer);searchController?.abort();const id=++searchSequence;book.query=query;persist();searchResults=[];searchMessage=query.trim().length>=2?t('Searching…','Söker…'):'';renderSearchResults();
 if(query.trim().length<2)return;
 queryTimer=setTimeout(async()=>{
  const controller=new AbortController();searchController=controller;
  try{
   const url=new URL('https://geocoding-api.open-meteo.com/v1/search');Object.entries({name:query.trim(),count:10,language:'sv',format:'json'}).forEach(([k,v])=>url.searchParams.set(k,v));
   const r=await fetchJSON(url.href,{ttl:86400,signal:controller.signal,validate:raw=>{
    if(raw.error||raw.results!==undefined&&!Array.isArray(raw.results))throw new Error('Search format changed');
    return (raw.results||[]).map(p=>({id:'geo-'+p.id,name:p.name,lat:p.latitude,lon:p.longitude,region:[p.admin1,p.country].filter(Boolean).join(', ')})).filter(validPoint);
   }});if(id!==searchSequence||controller.signal.aborted)return;searchResults=r.data;searchMessage=searchResults.length?'':t('No matching places. Try a nearby town.','Inga platser hittades. Prova en närliggande ort.');
  }catch(e){if(id!==searchSequence||controller.signal.aborted)return;searchMessage=t('Search unavailable. Check your connection and try again.','Sökning saknas. Kontrollera anslutningen och försök igen.');}
  renderSearchResults();
 },400);
}
function renderSearchResults(){const root=$('search-results');root.replaceChildren();if(searchMessage){const p=document.createElement('p');p.textContent=searchMessage;root.append(p);if(searchMessage.startsWith(t('Search unavailable','Sökning saknas'))){const retry=document.createElement('button');retry.className='text-action';retry.textContent=t('Retry search','Sök igen');retry.onclick=()=>searchPlaces(book.query);root.append(retry);}}
 for(const p of searchResults){const button=document.createElement('button');button.className='search-result';const saved=book.places.some(v=>pointKey(v)===pointKey(p));button.innerHTML=`<span class="search-result-label"><span>${escape(p.name)}</span><small>${escape(p.region)}</small></span><span class="search-result-action">${saved?t('Saved','Sparad'):'+'}</span>`;button.onclick=()=>{const existing=book.places.find(v=>pointKey(v)===pointKey(p));if(!existing&&book.places.length>=100){searchMessage=t('You have 100 saved places. Remove a place before adding another.','Du har 100 sparade platser. Ta bort en plats innan du lägger till en ny.');renderSearchResults();return;}if(!existing)book.places.push({id:p.id,name:p.name,lat:p.lat,lon:p.lon,detail:p.region});book.query='';searchResults=[];searchMessage='';selectPlace(existing?.id||p.id);};root.append(button);}
}
async function currentLocation(){
 if(locating)return;closePlaces();if(!navigator.geolocation){locationError=()=>t('Location is unavailable in this browser. Choose a saved place or search by name.','Plats saknas i den här webbläsaren. Välj en sparad plats eller sök på namn.');renderPlaces();return;}
 const generation=++locationGeneration;locating=true;locationError=null;renderPlaces();
 navigator.geolocation.getCurrentPosition(position=>{
  if(generation!==locationGeneration||document.hidden)return;locating=false;
  const fix={id:'current',name:'Current location',lat:position.coords.latitude,lon:position.coords.longitude,fixed:Math.floor(position.timestamp/1000)};
  if(!validPoint(fix)){locationError=()=>t('Location returned an invalid fix. Try again.','Ogiltig position. Försök igen.');renderPlaces();return;}
  book.current=fix;book.query='';selectPlace('current');
 },e=>{if(generation!==locationGeneration)return;locating=false;locationError=()=>e.code===1?t('Location permission is blocked. Allow location in this site’s browser permissions, then tap Current location again.','Platsåtkomst är blockerad. Tillåt plats för den här sidan i webbläsaren och tryck på Aktuell plats igen.'):e.code===3?t('Location timed out. Check that location is enabled, then tap Current location to retry.','Tidsgränsen nåddes. Kontrollera att platstjänster är på och tryck på Aktuell plats igen.'):t('Location is unavailable. Enable location services, then tap Current location to retry.','Plats saknas. Slå på platstjänster och tryck på Aktuell plats igen.');renderPlaces();},{enableHighAccuracy:false,timeout:25000,maximumAge:60000});
}
function renderSources(){
 const data=radar.details(),now=nowSeconds();
 const unloaded=t('Not loaded','Inte hämtad'),fetched=t('Fetched ','Hämtad ');
 const status=forecastFreshness(forecast,now)==='fresh'?t('Fresh','Aktuell'):t('Old','Gammal');
 $('forecast-source-state').textContent=[
   forecast?status:unloaded, fetched+stamp(forecast?.fetched),
   t('Valid through ','Giltig till ')+stamp(forecast?.hours.at(-1)?.t),
   forecastError?t('Forecast issue: ','Prognosfel: ')+forecastError:null
 ].filter(Boolean).join('\n');
 $('met-source-state').textContent=[
   data.nowcast?(freshNowcast(data.nowcast,now)?t('Fresh','Aktuell'):t('Old or no coverage','Gammal eller saknar täckning')):unloaded,
   t('Updated ','Uppdaterad ')+stamp(data.nowcast?.updated),
   fetched+stamp(data.nowcast?.fetched),t('Coverage ','Täckning ')+(data.nowcast?.coverage??unloaded),
   data.nowcastError?t('MET issue: ','MET-fel: ')+data.nowcastError:null
 ].filter(Boolean).join('\n');
 $('radar-source-state').textContent=[
   t('Observed ','Observerad ')+stamp(data.observation),fetched+stamp(data.fetched),
   data.warning?t('Radar issue: ','Radarfel: ')+data.warning:null
 ].filter(Boolean).join('\n');
 $('place-source-state').textContent=point.name+' · '+point.lat.toFixed(4)+', '+point.lon.toFixed(4)+(book.selected==='current'?t('\nLocation fix ','\nSenaste position ')+stamp(book.current?.fixed):'');
 $('fullscreen-source-details').hidden=!fullscreenIssue;$('fullscreen-source-state').textContent=fullscreenIssue||'';
 $('forecast-request').hidden=!forecast;if(forecast)$('forecast-request').href=forecastURL(point);
 $('radar-request').hidden=!data.url;if(data.url)$('radar-request').href=data.url;
 renderHistory();
}
function renderHistory(){
 const el=$('history'),list=snapshots(point);el.replaceChildren();
 const add=(parent,tag,text,cls='')=>{
   const node=document.createElement(tag);node.textContent=text;node.className=cls;parent.append(node);return node;
 };
 if(list.length<2){
   add(el,'h2',t('Collecting the first forecast','Hämtar den första prognosen'));
   add(el,'p',t('Comparisons appear after a later fetch changes the same forecast hours. Only forecasts saved in this browser are compared.','Jämförelser visas när en senare hämtning ändrar samma prognostimmar. Bara prognoser som sparats i den här webbläsaren jämförs.'),'quiet');
   return;
 }
 const previous=list.at(-2),latest=list.at(-1),changes=compareForecasts(previous,latest);
 add(el,'p',stamp(previous.fetched)+' → '+stamp(latest.fetched),'quiet');
 add(el,'p',t('Same valid hour · previous → latest','Samma prognostimme · föregående → senaste'),'history-key');
 if(!changes.length)add(el,'p',t('No changes at shared future hours.','Inga ändringar för gemensamma kommande timmar.'),'quiet');
 for(const c of changes.slice(0,72)){
   const row=add(el,'div','','history-row');
   add(row,'span',dateLabel(c.t-HOUR)+'\n'+time(c.t-HOUR)+'–'+time(c.t));
   const values=add(row,'div','');
   const delta=(key,digits=1)=>value(c.before[key],digits)+' → '+value(c.after[key],digits);
   add(values,'div',delta('amount')+' mm','history-key');
   add(values,'div',delta('probability',0)+'% / h','quiet');
   if(c.before.temperature!==c.after.temperature)add(values,'div',time(c.t)+' · '+delta('temperature')+' °C');
 }
}

// A single browser history entry represents the open surface. Inside it, restore
// the actual caller including its focus and scroll, even when switching to Places.
let sheet='home',callers=[],placeCaller=null;
function rememberSheet(focus){
 return {name:sheet,scroll:$('sheet-scroll').scrollTop,focus,expanded:sheetExpanded};
}
function showSheet(name,restore){
 sheet=name;
 const titles={evidence:t('Rain evidence','Regnunderlag'),home:t('Settings','Inställningar'),sources:t('Sources & freshness','Källor och aktualitet'),changes:t('Forecast changes','Prognosändringar'),browser:t('Browser data','Webbläsardata'),about:t('About Cloudbreak','Om Cloudbreak')};
 $('settings-title').textContent=titles[name];
 $('settings-point').textContent=point.name;
 $('sheet-back').hidden=!callers.length;
 $('sheet-back').setAttribute('aria-label',['sources','evidence'].includes(callers.at(-1)?.name)?t('Back to sources','Tillbaka till källor'):t('Back to settings','Tillbaka till inställningar'));
 $('settings').dataset.sheet=name;
 for(const section of $('settings').querySelectorAll('[data-sheet]'))section.hidden=section.dataset.sheet!==(name==='evidence'?'sources':name);
 $('rain-evidence').hidden=name!=='evidence';
 setSheetExpanded(restore?.expanded??true);
 $('tooltip').hidden=true;
 if(!$('settings').open)$('settings').showModal();
 $('sheet-scroll').scrollTop=restore?.scroll??0;
 (restore?.focus??(callers.length?$('sheet-back'):$('sheet-handle'))).focus({preventScroll:true});
 rememberOverlay('settings');
}
function setSheetExpanded(expanded){
 sheetExpanded=expanded;$('settings').dataset.expanded=String(expanded);delete $('settings').dataset.dragging;$('settings').style.removeProperty('height');
 $('sheet-handle').setAttribute('aria-expanded',expanded);
 $('sheet-handle').setAttribute('aria-label',t(expanded?'Collapse':'Expand',expanded?'Fäll ihop':'Fäll ut')+' '+$('settings-title').textContent);
}
function dismissSettings(){
 const caller=callers.pop();
 if(caller)showSheet(caller.name,caller);
 else $('settings').close();
}
function openSettings(name='home'){
 callers=[];placeCaller=null;
 renderSources();updateFullscreen();showSheet(name);
}
for(const button of document.querySelectorAll('[data-open-sheet]'))button.onclick=()=>{
 callers.push(rememberSheet(button));showSheet(button.dataset.openSheet);
};
$('sheet-back').onclick=dismissSettings;
$('settings-places').onclick=()=>{
 placeCaller=rememberSheet($('settings-places'));$('settings').close();openPlaces();
};
$('app-settings').onclick=()=>{
 const row=$('language-row');row.hidden=!row.hidden;
 $('app-settings').setAttribute('aria-expanded',!row.hidden);
 if(!row.hidden){setSheetExpanded(true);row.scrollIntoView({block:'nearest'});}
};
function updateLanguage(){
 translatePage();
 $('language').value=language;
 $('nowcast').setAttribute('aria-label',t('MET Norway point nowcast, open source details','MET Norways korttidsprognos, öppna källor'));
 point=displayPoint();
 updateHeader();renderLocationStatus();updateFullscreen();
 radar.setPoint(point);radar.localize();
 if(forecast)renderCharts();
 else renderEmptyForecast();
 updateForecastNotice();
 if($('settings').open){
  renderSources();
  showSheet(sheet,rememberSheet($('language')));
  $('language-row').scrollIntoView({block:'nearest'});
 }
}
$('language').onchange=()=>{
 setLanguage($('language').value);
 saveLanguage(language);updateLanguage();
};
function updateFullscreen(){
 const active=!!document.fullscreenElement;
 $('fullscreen-label').textContent=active?t('Exit fullscreen','Avsluta helskärm'):t('Fullscreen','Helskärm');
 $('fullscreen').querySelector('[data-icon]').innerHTML=icon(active?'exitfullscreen':'fullscreen');
 $('fullscreen').setAttribute('aria-pressed',active);
 $('fullscreen').disabled=!document.fullscreenEnabled;
 $('fullscreen-help').textContent=t('Tap Fullscreen to fill the screen. Exit from Settings or press Esc. Keyboard shortcut Shift+F.','Tryck på Helskärm för att fylla skärmen. Avsluta i Inställningar eller med Esc. Kortkommando Skift+F.');
 if($('fullscreen').disabled){
  $('fullscreen-label').textContent=t('Fullscreen unavailable','Helskärm saknas');
  $('fullscreen-help').textContent=t('This browser does not support page fullscreen. Its Add to Home Screen option may offer a standalone window.','Webbläsaren saknar stöd för helskärm. Prova att lägga till sidan på hemskärmen.');
 }
}
function fullscreenFeedback(message){notice('fullscreen-error',message);if(!$('settings').open)showTooltip($('settings-toggle'),message);else if($('settings').querySelector('[data-sheet="home"]').hidden)showTooltip($('sheet-handle'),message);}
async function toggleFullscreen(){const leaving=!!document.fullscreenElement;try{if(leaving)await document.exitFullscreen();else if(document.fullscreenEnabled)await document.documentElement.requestFullscreen();else{fullscreenIssue='document.fullscreenEnabled is false';fullscreenFeedback(t('Fullscreen is unavailable in this browser.','Helskärm saknas i den här webbläsaren.'));if($('settings').open)renderSources();updateFullscreen();return;}fullscreenIssue=null;notice('fullscreen-error',null);$('tooltip').hidden=true;}catch(e){fullscreenIssue=`${e.name}: ${e.message}`;fullscreenFeedback(t(`Fullscreen could not ${leaving?'exit':'open'}. Try the browser’s fullscreen command.`,'Det gick inte att byta helskärmsläge. Prova webbläsarens helskärmskommando.'));if($('settings').open)renderSources();}updateFullscreen();}
document.addEventListener('fullscreenchange',()=>{updateFullscreen();requestAnimationFrame(()=>{renderCharts();radar.draw();});});
function downloadBackup(){const blob=new Blob([JSON.stringify(exportBook(book),null,2)],{type:'application/json'}),url=URL.createObjectURL(blob),a=document.createElement('a');a.href=url;a.download='Cloudbreak-places-'+new Date().toISOString().slice(0,10)+'.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),30000);notice('backup-status',t('Backup exported. It contains saved places and any last actual location fix. Keep it private.','Säkerhetskopian har exporterats. Den innehåller sparade platser och din eventuella senaste position. Förvara den privat.'));}
async function previewImport(file){incomingBackup=null;$('import-preview').replaceChildren();notice('backup-status',null);if(!file)return;
 try{if(file.size>500000)throw new Error(t('Backup is too large (maximum 500 KB)','Säkerhetskopian är för stor (högst 500 kB)'));const incoming=parseBackup(await file.text());incomingBackup=incoming;const text=document.createElement('p');text.textContent=t(`${incoming.places.length} saved place${incoming.places.length===1?'':'s'} in ${file.name}. Merge into this browser and keep existing names and selection.`,`${incoming.places.length} sparade platser i ${file.name}. Befintliga namn och vald plats behålls.`);const apply=document.createElement('button');apply.className='text-action';apply.textContent=t('Merge places','Slå ihop platser');apply.onclick=()=>{try{book=mergeBooks(book,incomingBackup);persist();point=displayPoint();renderPlaces();$('import-preview').replaceChildren();notice('backup-status',t('Places imported. Open the location menu to choose one.','Platser importerade. Öppna platsmenyn för att välja en.'));incomingBackup=null;}catch(e){notice('backup-status',t('Check your Cloudbreak places backup. ','Kontrollera din säkerhetskopia av platser i Cloudbreak. ')+e.message);}};const cancel=document.createElement('button');cancel.className='text-action';cancel.textContent=t('Cancel','Avbryt');cancel.onclick=()=>{incomingBackup=null;$('import-preview').replaceChildren();};$('import-preview').append(text,apply,cancel);
 }catch(e){notice('backup-status',t('Check your Cloudbreak places backup. ','Kontrollera din säkerhetskopia av platser i Cloudbreak. ')+e.message);}
 $('import').value='';
}
$('place-toggle').onclick=()=>{$('places').hidden?openPlaces():dismissPlaces();};
$('place-search-clear').onclick=()=>{editing=null;$('place-search').value='';searchPlaces('');renderPlaces();$('place-search').focus({preventScroll:true});};
$('place-search').oninput=e=>{editing=null;searchPlaces(e.target.value);renderPlaces();};$('current-location').onclick=currentLocation;
$('hour').onclick=()=>switchScale('hour');$('day').onclick=()=>switchScale('day');$('forecast-tab').onclick=()=>switchView('forecast');$('radar-tab').onclick=()=>switchView('radar');
$('return-now').onclick=goNow;
$('refresh').onclick=()=>{if(book.selected==='current')currentLocation();loadWeather();if(view==='radar')radar.load();};
// Consume only a vertical pull starting at the top; chart pans and ordinary scrolling stay native.
const pullGesture=new PullRefreshGesture(), weatherMain=document.querySelector('main');
const pullIndicator=document.createElement('div'); pullIndicator.id='pull-refresh'; pullIndicator.setAttribute('aria-hidden','true'); pullIndicator.innerHTML=icon('refresh'); weatherMain.before(pullIndicator);
let pullTouch=null;
function resetPull(){pullTouch=null;pullGesture.release();weatherMain.style.transform='';weatherMain.dataset.pulling='false';pullIndicator.hidden=true;}
resetPull();
weatherMain.addEventListener('touchstart',event=>{
 if(event.touches.length!==1||scrollY>0||$('settings').open||!$('places').hidden||event.target.closest('button:not(.hour-cell),input,a,audio'))return;
 const t=event.touches[0];pullTouch={x:t.clientX,y:t.clientY,last:t.clientY,axis:null};pullGesture.release();
},{passive:true});
weatherMain.addEventListener('touchmove',event=>{
 if(!pullTouch)return;
 if(event.touches.length!==1||$('settings').open||!$('places').hidden){resetPull();return;}
 const t=event.touches[0], dx=t.clientX-pullTouch.x, dy=t.clientY-pullTouch.y;
 if(!pullTouch.axis && Math.max(Math.abs(dx),Math.abs(dy))>8)pullTouch.axis=Math.abs(dx)>Math.abs(dy)?'horizontal':'vertical';
 if(pullTouch.axis!=='vertical'||(dy<=0&&!pullGesture.distance&&!pullGesture.triggered)||scrollY>0)return;
 if(event.cancelable)event.preventDefault();
 const refresh=pullGesture.drag(t.clientY-pullTouch.last,forecastLoading);pullTouch.last=t.clientY;
 weatherMain.dataset.pulling=String(!pullGesture.triggered);weatherMain.style.transform=`translateY(${pullGesture.distance}px)`;
 pullIndicator.hidden=!pullGesture.distance;pullIndicator.style.transform=`translateY(${pullGesture.distance/2}px)`;
 if(refresh)$('refresh').click();
},{passive:false});
weatherMain.addEventListener('touchend',resetPull,{passive:true});weatherMain.addEventListener('touchcancel',resetPull,{passive:true});
$('settings-toggle').onclick=()=>openSettings();$('radar-info').onclick=()=>openSettings('evidence');
$('settings').addEventListener('cancel',e=>{e.preventDefault();dismissSettings();});
$('settings').addEventListener('close',forgetOverlay);
let sheetDrag=null,sheetDragged=false;
$('sheet-handle').onpointerdown=e=>{if(e.button!==0)return;sheetDragged=false;sheetDrag={pointer:e.pointerId,y:e.clientY,height:$('settings').getBoundingClientRect().height,expanded:sheetExpanded};$('sheet-handle').setPointerCapture(e.pointerId);};
$('sheet-handle').onpointermove=e=>{if(!sheetDrag||e.pointerId!==sheetDrag.pointer)return;const delta=e.clientY-sheetDrag.y;if(Math.abs(delta)<6&&!sheetDragged)return;sheetDragged=true;const natural=$('sheet-scroll').scrollHeight+$('sheet-handle').offsetHeight;$('settings').dataset.dragging='true';$('settings').style.height=Math.max(48,Math.min(window.innerHeight,natural,sheetDrag.height-delta))+'px';};
$('sheet-handle').onpointerup=e=>{if(!sheetDrag||e.pointerId!==sheetDrag.pointer)return;const delta=e.clientY-sheetDrag.y,wasExpanded=sheetDrag.expanded;sheetDrag=null;if(sheetDragged&&delta>40&&!wasExpanded){$('settings').close();setSheetExpanded(false);}else setSheetExpanded(Math.abs(delta)>40?delta<0:wasExpanded);};
$('sheet-handle').onpointercancel=()=>{sheetDrag=null;sheetDragged=true;setSheetExpanded(sheetExpanded);};
$('sheet-handle').onclick=()=>{if(sheetDragged){sheetDragged=false;return;}setSheetExpanded(!sheetExpanded);};
$('sheet-handle').onkeydown=e=>{if(e.key==='ArrowUp'||e.key==='ArrowDown'){e.preventDefault();setSheetExpanded(e.key==='ArrowUp');}};
$('nowcast').setAttribute('role','button');$('nowcast').tabIndex=0;
$('nowcast').onclick=()=>{openSettings('sources');};$('nowcast').onkeydown=e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();$('nowcast').click();}};
$('fullscreen').onclick=toggleFullscreen;$('export').onclick=downloadBackup;$('import').onchange=e=>previewImport(e.target.files[0]);
$('fullscreen-info').onblur=()=>{$('tooltip').hidden=true;};
$('fullscreen-info').onpointerleave=event=>{if(event.pointerType==='mouse'&&document.activeElement!==$('fullscreen-info'))$('tooltip').hidden=true;};
const fullscreenHelp=()=>showTooltip($('fullscreen-info'),$('fullscreen-help').textContent);
$('fullscreen-info').onclick=fullscreenHelp;$('fullscreen-info').onfocus=fullscreenHelp;$('fullscreen-info').onpointerenter=e=>{if(e.pointerType==='mouse')fullscreenHelp();};
$('settings').addEventListener('click',e=>{if(e.target===$('settings')){const r=$('settings').getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)$('settings').close();}});
let dismissingPlacePointer=false;
document.addEventListener('pointerdown',e=>{dismissingPlacePointer=false;if(!$('places').hidden&&!e.target.closest('#places')&&!e.target.closest('#place-toggle')){dismissingPlacePointer=true;e.preventDefault();e.stopPropagation();dismissPlaces();}},{capture:true});
document.addEventListener('click',e=>{if(dismissingPlacePointer){dismissingPlacePointer=false;e.preventDefault();e.stopPropagation();}},{capture:true});
let resizeTimer;window.addEventListener('resize',()=>{clearTimeout(resizeTimer);resizeTimer=setTimeout(()=>{if(view==='forecast'){renderCharts();}if(!$('places').hidden)positionPlaces();radar.draw();},150);});
document.addEventListener('visibilitychange',()=>{
 if(document.hidden){lastVisible=false;cancelForecast();radar.cancel();searchController?.abort();clearTimeout(queryTimer);locationGeneration++;locating=false;renderLocationStatus();}
 else if(!lastVisible){lastVisible=true;const hour=Math.floor(nowSeconds()/HOUR);if(hour!==lastHour){lastHour=hour;updateHeader();initialPosition=true;renderCharts();}loadWeather();if(view==='radar')radar.show(true);if(!$('places').hidden&&book.query.trim().length>=2)searchPlaces(book.query);}
});
window.addEventListener('online',()=>{loadWeather();if(view==='radar')radar.load();});
window.addEventListener('offline',updateForecastNotice);
setInterval(()=>{if(document.hidden)return;const hour=Math.floor(nowSeconds()/HOUR);if(hour!==lastHour){lastHour=hour;updateHeader();renderCharts();}renderLocationStatus();loadWeather();if(view==='radar')radar.load();},60000);
updateLanguage();loadWeather();
renderLocationStatus();
if('serviceWorker'in navigator&&location.protocol!=='file:')navigator.serviceWorker.register('./sw.js',{scope:'./'}).catch(()=>{});
