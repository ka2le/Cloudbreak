import {HOUR,nowSeconds,finite,value,time,dateLabel,stamp,dayKey,dayStart,isoWeek,pointKey,validPoint,forecastURL,parseForecast,hourlyBuckets,dailyBuckets,solarEvents,weatherType,describeWeather,forecastFreshness,compareForecasts} from './weather.js';
import {loadBook,saveBook,selectedPoint,exportBook,parseBackup,mergeBooks,fetchJSON,loadForecast,saveSnapshot,snapshots,onStorageWarning} from './storage.js';
import {icon,hydrateIcons,weatherIcon} from './icons.js';
import {Radar} from './radar.js';
const $=id=>document.getElementById(id);
const escape=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
let book=loadBook(),point=selectedPoint(book),forecast=null,forecastError=null,forecastLoading=false,forecastController;
let scale='hour',view='forecast',buckets=[],solar=[],cell=76,selected=null,offsets={hour:0,day:0},initialPosition=true;
let renderedScale='hour';
const viewOffsets={forecast:0,radar:0};
let queryTimer,searchController,searchSequence=0,searchResults=[],searchMessage='',editing=null,locationGeneration=0,locating=false,locationError=null,undoDelete=null;
let incomingBackup=null,lastHour=Math.floor(nowSeconds()/HOUR),lastVisible=document.visibilityState==='visible',fullscreenIssue=null;
const radar=new Radar(()=>{if($('settings').open)renderSources();});
onStorageWarning(message=>notice('storage-notice',message));
hydrateIcons();
function notice(id,message){const el=$(id);el.textContent=message||'';el.hidden=!message;}
function persist(){saveBook(book);}
function updateHeader(){ $('place-name').textContent=point.name;$('week').textContent='V'+isoWeek(nowSeconds());$('week').hidden=view!=='forecast';document.querySelector('.scale').hidden=view!=='forecast';$('hour').setAttribute('aria-pressed',scale==='hour');$('day').setAttribute('aria-pressed',scale==='day'); }
function renderLocationStatus(){
 const el=$('location-notice');el.replaceChildren();
 if(!$('places').hidden){el.hidden=true;return;}
 const old=book.selected==='current'&&nowSeconds()-(book.current?.fixed||0)>900;
 if(!locationError&&!locating&&!old){el.hidden=true;return;}
 el.hidden=false;
 const message=locationError?'Location could not update.':locating?'Finding your location…':'Using your last actual location fix.';
 el.append(document.createTextNode(message));
 if(!locating){const action=document.createElement('button');action.className='text-action';action.textContent=locationError?'Places / retry':'Update location';action.onclick=locationError?openPlaces:currentLocation;el.append(action);}
}
function updateForecastNotice(){
 const state=forecastFreshness(forecast);
 const saved=forecast&&!navigator.onLine?'Offline · showing your saved forecast.':forecast&&forecastError?'Saved forecast. Live refresh failed; retry with Refresh.':state==='stale'?'Saved forecast is old or outside its valid horizon. Refresh when online.':null;
 notice('forecast-notice',saved);
}
async function loadWeather(){
 if(forecastLoading||document.hidden)return;
 const key=pointKey(point),url=forecastURL(point);const controller=new AbortController();forecastController=controller;forecastLoading=true;
 $('refresh').setAttribute('aria-busy','true');
 if(!forecast){forecast=loadForecast(url,parseForecast);if(forecast){solar=solarEvents(forecast,point);renderCharts();}}
 if(!forecast){$('empty-forecast').hidden=false;$('empty-forecast').textContent='Loading forecast…';$('charts').hidden=true;}
 try{
  const result=await fetchJSON(url,{ttl:1800,validate:parseForecast,signal:controller.signal});
  if(controller.signal.aborted||key!==pointKey(point))return;
  const changed=!forecast||forecast.fetched!==result.data.fetched;
  forecast=result.data;forecast.url=url;forecastError=null;
  if(changed||!buckets.length){solar=solarEvents(forecast,point);saveSnapshot(point,forecast);if(view==='forecast')renderCharts();}
 }catch(e){if(controller.signal.aborted)return;forecastError=e.message;
  if(!forecast){$('empty-forecast').hidden=false;$('empty-forecast').replaceChildren();const text=document.createElement('p');text.textContent='Forecast unavailable. Check your connection, then retry.';const retry=document.createElement('button');retry.className='text-action';retry.textContent='Retry forecast';retry.onclick=()=>loadWeather();$('empty-forecast').append(text,retry);}
 }finally{if(forecastController===controller){forecastLoading=false;$('refresh').setAttribute('aria-busy','false');updateForecastNotice();if($('settings').open)renderSources();}}
}
function cancelForecast(){forecastController?.abort();forecastController=null;forecastLoading=false;$('refresh').setAttribute('aria-busy','false');}
function selectPlace(id,{close=true}={}) {
 locationGeneration++;locating=false;locationError=null;
 const before=pointKey(point);book.selected=id;point=selectedPoint(book);persist();updateHeader();renderLocationStatus();
 if(before!==pointKey(point)){
  cancelForecast();forecast=null;forecastError=null;selected=null;initialPosition=true;offsets={hour:0,day:0};solar=[];buckets=[];
  $('charts').hidden=true;$('empty-forecast').hidden=false;$('empty-forecast').textContent='Loading forecast…';notice('forecast-notice',null);
  radar.setPoint(point);loadWeather();
 }else radar.setPoint(point);
 if(close)closePlaces();else renderPlaces();
}
function switchScale(next){if(scale===next)return;offsets[scale]=$('rain-scroll').scrollLeft;const target=offsets[next];scale=next;selected=null;initialPosition=false;updateHeader();renderCharts();syncScroll(target);}
function switchView(next){
 if(next===view)return;
 viewOffsets[view]=window.scrollY;view=next;
 $('forecast-view').hidden=view!=='forecast';$('radar-view').hidden=view!=='radar';$('day-nav').hidden=view!=='forecast';$('forecast-tab').setAttribute('aria-pressed',view==='forecast');$('radar-tab').setAttribute('aria-pressed',view==='radar');
 closePlaces();$('tooltip').hidden=true;updateHeader();
 if(view==='forecast'){renderCharts();renderDayContext();}
 radar.show(view==='radar');window.scrollTo({top:viewOffsets[view],behavior:'instant'});
}
function highlights(height){const now=nowSeconds();return buckets.map((b,i)=>{const current=now>=b.start&&now<b.end,chosen=selected===i;return `${current?`<rect class="now-highlight" x="${i*cell+2}" y="0" width="${cell-4}" height="${height}" rx="12"/>`:''}${chosen?`<rect class="selection-highlight" x="${i*cell+2}" y="0" width="${cell-4}" height="${height}" rx="12"/>`:''}`;}).join('');}
function pathFor(key,y){let drawing=false;return buckets.map((b,i)=>{if(!finite(b[key])){drawing=false;return '';}const prefix=drawing?'L':'M';drawing=true;return `${prefix}${i*cell+cell/2},${y(b[key])}`;}).join(' ');}
function partial(b,key){return b.partial[key]?'*':'';}
function text(x,y,label,cls=''){return `<text x="${x}" y="${y}" text-anchor="middle"${cls?` class="${cls}"`:''}>${escape(label)}</text>`;}
function svg(width,height,body){return `<svg class="chart-svg" width="${width}" height="${height}" viewBox="0 0 ${width} ${height}" aria-hidden="true">${body}</svg>`;}
function renderCharts(){
 if(!forecast||view!=='forecast')return;
 const previous=$('rain-scroll').scrollLeft;
 const previousFirst=buckets[0]?.start,selectedStart=selected===null?null:buckets[selected]?.start,previousCell=cell;
 const now=Math.floor(nowSeconds()/HOUR)*HOUR;
 const end=Math.min(forecast.hours.at(-1).t,now+72*HOUR);
 const first=Math.max(forecast.hours[0].t,now-HOUR);
 buckets=scale==='hour'?hourlyBuckets(forecast,first,end):dailyBuckets(forecast,dayKey(now),end);
 if(selectedStart!==null){const index=buckets.findIndex(b=>b.start===selectedStart);selected=index<0?null:index;}
 if(!buckets.length){$('charts').hidden=true;$('empty-forecast').hidden=false;$('empty-forecast').textContent='Saved forecast has no hours in this time range. Refresh when online.';return;}
 $('charts').hidden=false;$('empty-forecast').hidden=true;
 const viewport=$('rain-scroll').clientWidth||window.innerWidth-20;
 cell=scale==='hour'?(window.innerWidth<520?76:86):Math.max(170,Math.floor(viewport/buckets.length));
 const width=buckets.length*cell;
 $('chance-unit').textContent=scale==='day'?'% max/h':'%';
 $('temperature-key').textContent=scale==='day'?'High / low':'';
 $('rain-scroll').setAttribute('aria-label',`${scale==='day'?'Daily':'Hourly'} precipitation; swipe or use left and right arrow keys to browse`);
 const row=document.createElement('div');row.className='hours-row';row.style.width=width+'px';
 for(const [i,b]of buckets.entries()){
  const btn=document.createElement('button');btn.className='hour-cell'+(nowSeconds()>=b.start&&nowSeconds()<b.end?' now':'')+(selected===i?' selected':'');btn.style.width=cell+'px';btn.dataset.index=i;
  btn.innerHTML=`<span class="time">${scale==='hour'?time(b.start).slice(0,2):escape(dateLabel(b.start))}</span>${weatherIcon(b)}`;
  btn.setAttribute('aria-label',`${stamp(b.start)}, ${describeWeather(b)}; precipitation ${value(b.amount)} millimetres${partial(b,'amount')?' partial':''}; ${value(b.probability,0)} percent${scale==='day'?' maximum hourly chance':''}; temperature ${value(b.temperature)}${scale==='day'?' to '+value(b.high):''} degrees; wind ${value(b.wind)}, gusts ${value(b.gust)} metres per second. Inspect.`);
  btn.onclick=()=>{selected=i;renderHighlights();showInspection(i);showTooltip(btn,describeWeather(b));};
  btn.onkeydown=e=>{if(e.key==='ArrowRight'||e.key==='ArrowLeft'){e.preventDefault();const n=Math.max(0,Math.min(buckets.length-1,i+(e.key==='ArrowRight'?1:-1)));row.children[n].focus({preventScroll:true});ensureColumn(n);}};
  row.append(btn);
 }
 const rainHeight=228,base=205;
 const maxAmount=Math.max(1,...buckets.map(b=>b.amount).filter(finite));
 const maxBar=scale==='day'?74:80;
 let rainBody=highlights(rainHeight);
 rainBody+=`<line class="grid-line" x1="0" y1="${base}" x2="${width}" y2="${base}"/>`;
 rainBody+=`<path class="chance-line" d="${pathFor('probability',v=>108-v*.7)}"/>`;
 for(const [i,b]of buckets.entries()){
  const x=i*cell+cell/2;
  if(finite(b.probability)){const y=108-b.probability*.7;rainBody+=`<circle cx="${x}" cy="${y}" r="3" fill="#cbd5de"/>`+text(x,y-11,value(b.probability,0)+partial(b,'probability')+'%');}
  else rainBody+=text(x,97,'—','quiet-text');
  if(finite(b.amount)){const h=b.amount>0?Math.max(3,b.amount/maxAmount*maxBar):0;rainBody+=`<rect class="amount-bar" x="${x-10}" y="${base-h}" width="20" height="${h}" rx="5"/>`+text(x,base-h-9,value(b.amount)+partial(b,'amount'));}
  else rainBody+=text(x,base-9,'—','quiet-text');
 }
 const plot=document.createElement('div');plot.className='rain-chart';plot.innerHTML=svg(width,rainHeight,rainBody);plot.style.width=width+'px';
 const markers=[];
 for(const event of solar){const i=buckets.findIndex(b=>event.t>=b.start&&event.t<b.end);if(i<0)continue;const b=buckets[i],fraction=(event.t-b.start)/(b.end-b.start),x=(i+fraction)*cell;
  let y=132;if(scale==='day')y=event.kind==='sunrise'?117:event.kind==='sunset'?153:187;
  else if(markers.some(v=>Math.abs(v.x-x)<48&&v.y===y))y=176;
  markers.push({x,y});const button=document.createElement('button');button.className='solar-marker '+event.kind;button.style.left=x+'px';button.style.top=y+'px';
  const label=event.kind==='dusk'?'Calculated civil dusk':event.kind==='sunrise'?'Sunrise':'Sunset';button.setAttribute('aria-label',`${label} ${stamp(event.t)}`);button.innerHTML=`<span>${time(event.t)}</span>${icon(event.kind)}`;
  button.onclick=()=>showTooltip(button,`${label} ${time(event.t)}${event.kind==='dusk'?' · Sun 6° below horizon':''}`);
  plot.append(button);
 }
 $('rain-chart').replaceChildren(row,plot);$('rain-chart').style.width=width+'px';
 const temps=buckets.flatMap(b=>[b.temperature,b.high]).filter(finite);const low=temps.length?Math.min(...temps)-2:-5,high=temps.length?Math.max(...temps)+2:5;
 const yTemp=v=>110-(v-low)/(high-low)*75;
 let tempBody=highlights(148);
 tempBody+=`<line class="grid-line" x1="0" x2="${width}" y1="120" y2="120"/>`;
 if(scale==='day')tempBody+=`<path class="temp-line" d="${pathFor('high',yTemp)}"/>`;
 tempBody+=`<path class="temp-line ${scale==='day'?'low-line':''}" d="${pathFor('temperature',yTemp)}"/>`;
 for(const [i,b]of buckets.entries()){const x=i*cell+cell/2;
  if(finite(b.temperature)){const y=yTemp(b.temperature);tempBody+=`<circle cx="${x}" cy="${y}" r="2.5" fill="${scale==='day'?'#a3b7c6':'#5cb7f2'}"/>`+text(x,scale==='day'?y+20:y-12,value(b.temperature,0)+partial(b,'temperature')+'°');}else tempBody+=text(x,80,'—');
  if(scale==='day'&&finite(b.high)){const y=yTemp(b.high);tempBody+=`<circle cx="${x}" cy="${y}" r="2.5" fill="#5cb7f2"/>`+text(x,y-12,value(b.high,0)+partial(b,'temperature')+'°');}
 }
 $('temperature-chart').innerHTML=svg(width,148,tempBody);$('temperature-chart').style.width=width+'px';
 const maxWind=Math.max(5,...buckets.flatMap(b=>[b.wind,b.gust]).filter(finite)),yWind=v=>101-v/maxWind*48;
 let windBody=highlights(150)+`<path class="gust-line" d="${pathFor('gust',yWind)}"/>`+`<path class="temp-line" d="${pathFor('wind',yWind)}"/>`;
 for(const [i,b]of buckets.entries()){const x=i*cell+cell/2;
  if(finite(b.direction))windBody+=`<g transform="translate(${x} 23) rotate(${b.direction+180})" fill="none" stroke="#cbd5de" stroke-width="1.7"><path d="M0 10V-9m-5 5 5-5 5 5"/></g>`;
  else windBody+=text(x,26,'—','quiet-text');
  windBody+=text(x,128,value(b.wind)+partial(b,'wind'))+text(x,147,value(b.gust)+partial(b,'gust'),'quiet-text');
 }
 $('wind-chart').innerHTML=svg(width,154,windBody);$('wind-chart').style.width=width+'px';
 if(initialPosition){initialPosition=false;syncScroll(scale==='hour'?Math.max(0,Math.floor((now-first)/HOUR)-1)*cell:0);}
 else if(scale==='hour'&&renderedScale===scale&&previousFirst!==undefined&&previousFirst!==first)syncScroll(Math.max(0,previous/previousCell+(previousFirst-first)/HOUR)*cell);
 else syncScroll(previous);
 renderedScale=scale;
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
function showInspection(i){const b=buckets[i];if(!b)return;const el=$('inspection');el.hidden=false;
 const period=scale==='day'?`${dateLabel(b.start)} · ${Math.round((b.end-b.start)/HOUR)} hours`:`${dateLabel(b.start)} · ${time(b.start)}–${time(b.end)}`;
 el.innerHTML=`<button class="icon-button" id="inspection-close" aria-label="Close column details">${icon('close')}</button><strong>${escape(period)} · ${escape(describeWeather(b))}</strong><p>${value(b.amount)}${partial(b,'amount')} mm · ${value(b.probability,0)}${partial(b,'probability')}% ${scale==='day'?'maximum hourly chance':'chance in this hour'}</p><p>${value(b.temperature)}${scale==='day'?'–'+value(b.high):''}°C · wind ${value(b.wind)} m/s · gust ${value(b.gust)} m/s${finite(b.direction)?' · from '+Math.round(b.direction)+'°':''}</p><p>${scale==='day'?'Day totals / extrema; weather symbol sampled at local noon.':'Temperature, symbol and mean wind at '+time(b.start)+'. Precipitation and gusts over '+time(b.start)+'–'+time(b.end)+'.'}${Object.values(b.partial).some(Boolean)?' * Partial coverage.':''}</p>`;
 $('inspection-close').onclick=()=>{selected=null;el.hidden=true;renderHighlights();};
}
let syncing=false;
function syncScroll(left,source){if(syncing)return;syncing=true;for(const id of ['rain-scroll','temperature-scroll','wind-scroll'])if($(id)!==source)$(id).scrollLeft=left;syncing=false;offsets[scale]=left;renderDayContext();updateVisibleSnow();}
for(const id of ['rain-scroll','temperature-scroll','wind-scroll']){
 const el=$(id);el.addEventListener('scroll',()=>syncScroll(el.scrollLeft,el),{passive:true});
 el.addEventListener('keydown',e=>{if(e.target!==el)return;if(e.key==='ArrowLeft'||e.key==='ArrowRight'){e.preventDefault();syncScroll(el.scrollLeft+(e.key==='ArrowRight'?cell:-cell));}if(e.key==='Home'){e.preventDefault();goNow();}});
 let down=null;el.addEventListener('pointerdown',e=>{down={x:e.clientX,y:e.clientY,scroll:el.scrollLeft};});el.addEventListener('pointerup',e=>{
  if(e.target.closest('button')||!down||Math.hypot(e.clientX-down.x,e.clientY-down.y)>8||Math.abs(el.scrollLeft-down.scroll)>5)return;
  const index=Math.floor((e.clientX-el.getBoundingClientRect().left+el.scrollLeft)/cell);if(buckets[index]){selected=index;renderHighlights();showInspection(index);}
 });
}
function renderDayContext(){if(!buckets.length)return;const i=Math.max(0,Math.min(buckets.length-1,Math.floor($('rain-scroll').scrollLeft/cell))),b=buckets[i];$('day-context').textContent=scale==='hour'?dateLabel(b.start):'';$('visible-day').textContent=dateLabel(b.start);$('previous-day').disabled=$('rain-scroll').scrollLeft<2;$('next-day').disabled=$('rain-scroll').scrollLeft+$('rain-scroll').clientWidth>=$('rain-scroll').scrollWidth-2;}
function updateVisibleSnow(){if(!buckets.length)return;const left=Math.floor($('rain-scroll').scrollLeft/cell),right=left+Math.ceil($('rain-scroll').clientWidth/cell);const snow=buckets.slice(left,right+1).some(b=>b.snow>0||weatherType(b)==='snow');$('amount-unit').textContent=(snow?'Snow':'Rain')+', mm';}
function ensureColumn(i){const el=$('rain-scroll');if(i*cell<el.scrollLeft)syncScroll(i*cell);else if((i+1)*cell>el.scrollLeft+el.clientWidth)syncScroll((i+1)*cell-el.clientWidth);}
function browseDay(direction){const i=Math.min(buckets.length-1,Math.floor($('rain-scroll').scrollLeft/cell)),key=dayKey(buckets[i].start);let target;
 if(direction>0)target=buckets.findIndex(b=>dayKey(b.start)>key);
 else {const earlier=buckets.filter(b=>dayKey(b.start)<key);target=earlier.length?buckets.findIndex(b=>dayKey(b.start)===dayKey(earlier.at(-1).start)):0;}
 if(target>=0)syncScroll(target*cell);
}
function goNow(){selected=null;if(view==='radar')switchView('forecast');const now=nowSeconds(),i=buckets.findIndex(b=>now>=b.start&&now<b.end);syncScroll(Math.max(0,i-(scale==='hour'?1:0))*cell);renderHighlights();$('inspection').hidden=true;viewOffsets.forecast=0;window.scrollTo({top:0,behavior:'instant'});}
function showTooltip(anchor,message){const tip=$('tooltip');(anchor.closest('dialog')||document.body).append(tip);tip.textContent=message;tip.hidden=false;const r=anchor.getBoundingClientRect(),t=tip.getBoundingClientRect();tip.style.left=Math.max(8,Math.min(window.innerWidth-t.width-8,r.left+r.width/2-t.width/2))+'px';tip.style.top=(r.top>=t.height+12?r.top-t.height-6:r.bottom+6)+'px';}
document.addEventListener('pointerdown',()=>{$('tooltip').hidden=true;},{capture:true});
document.addEventListener('keydown',e=>{if(e.defaultPrevented)return;if(e.key==='Escape'){$('tooltip').hidden=true;if(!$('places').hidden){closePlaces();$('place-toggle').focus({preventScroll:true});}}if(e.shiftKey&&!e.ctrlKey&&!e.altKey&&!e.metaKey&&e.key.toLowerCase()==='f'&&!e.target.closest('input,textarea,[contenteditable=true]')){e.preventDefault();toggleFullscreen();}});
function openPlaces(){$('places').hidden=false;$('place-toggle').setAttribute('aria-expanded','true');$('place-search').value=book.query;renderPlaces();$('place-search').focus();if(book.query.trim().length>=2)searchPlaces(book.query);}
function closePlaces(){$('places').hidden=true;$('place-toggle').setAttribute('aria-expanded','false');renderLocationStatus();}
function focusPlace(id,action='select'){return $('saved-places').querySelector(`[data-place-id="${CSS.escape(id)}"][data-place-action="${action}"]`);}
function renderPlaces(){
 const root=$('saved-places'),active=root.contains(document.activeElement)?document.activeElement:null,focused=active?.dataset.placeId,action=active?.dataset.placeAction,scroll=$('places').scrollTop;root.replaceChildren();$('locating').textContent=locating?'Finding…':'';
 const all=[...book.places].sort((a,b)=>(b.id===book.favourite?1:0)-(a.id===book.favourite?1:0));
 const query=book.query.trim().toLocaleLowerCase();
 $('current-location').setAttribute('aria-current',book.selected==='current');
 for(const p of all.filter(p=>!query||p.id===book.favourite||p.name.toLocaleLowerCase().includes(query)||editing===p.id)){
  const row=document.createElement('div');row.className='saved-row';
  if(editing===p.id){const input=document.createElement('input');input.value=book.drafts[p.id]??p.name;input.maxLength=100;input.setAttribute('aria-label','Name for '+p.name);input.dataset.placeId=p.id;input.dataset.placeAction='name';
   input.oninput=()=>{book.drafts[p.id]=input.value;if(input.value.trim()){p.name=input.value.trim();if(book.selected===p.id){point=selectedPoint(book);updateHeader();radar.point=point;radar.draw();}}persist();};
   const finish=()=>{editing=null;renderPlaces();focusPlace(p.id,'rename')?.focus({preventScroll:true});};
   input.onkeydown=e=>{if(e.key==='Enter'||e.key==='Escape'){e.preventDefault();finish();}};
   row.append(input);const done=document.createElement('button');done.className='icon-button';done.setAttribute('aria-label','Done renaming');done.innerHTML=icon('check');done.onclick=finish;done.dataset.placeId=p.id;done.dataset.placeAction='done';row.append(done);
  }else{
   const select=document.createElement('button');select.className='select-place';select.dataset.placeId=p.id;select.dataset.placeAction='select';select.setAttribute('aria-current',book.selected===p.id);select.innerHTML=`<i class="selected-dot${book.selected===p.id?'':' empty'}"></i><span>${escape(p.name)}</span>`;select.onclick=()=>selectPlace(p.id);row.append(select);
   const actions=document.createElement('div');actions.className='place-actions';
   const star=document.createElement('button');star.className='icon-button';star.dataset.placeId=p.id;star.dataset.placeAction='favourite';star.setAttribute('aria-label',(book.favourite===p.id?'Remove favourite ':'Favourite ')+p.name);star.setAttribute('aria-pressed',book.favourite===p.id);star.innerHTML=icon('star');star.onclick=()=>{book.favourite=book.favourite===p.id?null:p.id;persist();renderPlaces();};actions.append(star);
   const edit=document.createElement('button');edit.className='icon-button';edit.dataset.placeId=p.id;edit.dataset.placeAction='rename';edit.setAttribute('aria-label','Rename '+p.name);edit.innerHTML=icon('edit');edit.onclick=()=>{editing=p.id;renderPlaces();const input=focusPlace(p.id,'name');input?.focus({preventScroll:true});input?.select();};actions.append(edit);row.append(actions);
  }
  if(editing===p.id){const del=document.createElement('button');del.className='icon-button';del.setAttribute('aria-label','Delete '+p.name);del.innerHTML=icon('trash');del.disabled=book.places.length===1;if(del.disabled)del.setAttribute('aria-description','Keep one saved place; add another before deleting this one.');del.onclick=()=>deletePlace(p.id);row.append(del);}
  root.append(row);
 }
 notice('location-error',locationError);
 renderLocationStatus();
 renderSearchResults();
 if(focused)focusPlace(focused,action)?.focus({preventScroll:true});
 $('places').scrollTop=scroll;
}
function deletePlace(id){const index=book.places.findIndex(p=>p.id===id);if(index<0||book.places.length===1)return;const removed=book.places[index];undoDelete={place:removed,index,favourite:book.favourite===id,selected:book.selected===id,draft:book.drafts[id]};book.places.splice(index,1);if(book.favourite===id)book.favourite=null;delete book.drafts[id];editing=null;
 if(book.selected===id){book.selected=book.favourite||book.places[0].id;selectPlace(book.selected,{close:false});}persist();renderPlaces();
 $('place-undo').hidden=false;$('place-undo').replaceChildren(document.createTextNode(removed.name+' removed. '));const undo=document.createElement('button');undo.textContent='Undo';undo.className='text-action';undo.onclick=()=>{if(!undoDelete)return;const v=undoDelete;book.places.splice(v.index,0,v.place);if(v.favourite)book.favourite=v.place.id;if(v.draft!==undefined)book.drafts[v.place.id]=v.draft;undoDelete=null;$('place-undo').hidden=true;persist();renderPlaces();focusPlace(v.place.id,'rename')?.focus({preventScroll:true});};$('place-undo').append(undo);undo.focus();
}
async function searchPlaces(query){
 clearTimeout(queryTimer);searchController?.abort();const id=++searchSequence;book.query=query;persist();searchResults=[];searchMessage=query.trim().length>=2?'Searching…':'';renderSearchResults();
 if(query.trim().length<2)return;
 queryTimer=setTimeout(async()=>{
  const controller=new AbortController();searchController=controller;
  try{
   const url=new URL('https://geocoding-api.open-meteo.com/v1/search');Object.entries({name:query.trim(),count:10,language:'en',format:'json'}).forEach(([k,v])=>url.searchParams.set(k,v));
   const r=await fetchJSON(url.href,{ttl:86400,signal:controller.signal,validate:raw=>{
    if(raw.error||raw.results!==undefined&&!Array.isArray(raw.results))throw new Error('Search format changed');
    return (raw.results||[]).map(p=>({id:'geo-'+p.id,name:p.name,lat:p.latitude,lon:p.longitude,region:[p.admin1,p.country].filter(Boolean).join(', ')})).filter(validPoint);
   }});if(id!==searchSequence||controller.signal.aborted)return;searchResults=r.data;searchMessage=searchResults.length?'':'No matching places. Try a nearby town.';
  }catch(e){if(id!==searchSequence||controller.signal.aborted)return;searchMessage='Search unavailable. Check your connection and try again.';}
  renderSearchResults();
 },400);
}
function renderSearchResults(){const root=$('search-results');root.replaceChildren();if(searchMessage){const p=document.createElement('p');p.textContent=searchMessage;root.append(p);if(searchMessage.startsWith('Search unavailable')){const retry=document.createElement('button');retry.className='text-action';retry.textContent='Retry search';retry.onclick=()=>searchPlaces(book.query);root.append(retry);}}
 for(const p of searchResults){const button=document.createElement('button');button.className='search-result';button.innerHTML=`<span>${escape(p.name)}</span><small>${escape(p.region)}</small>`;button.onclick=()=>{const existing=book.places.find(v=>pointKey(v)===pointKey(p));if(!existing&&book.places.length>=100){searchMessage='You have 100 saved places. Remove a place before adding another.';renderSearchResults();return;}if(!existing)book.places.push({id:p.id,name:p.name,lat:p.lat,lon:p.lon});book.query='';searchResults=[];searchMessage='';selectPlace(existing?.id||p.id);};root.append(button);}
}
async function currentLocation(){
 if(locating)return;if(!navigator.geolocation){locationError='Location is unavailable in this browser. Choose a saved place or search by name.';renderPlaces();return;}
 const generation=++locationGeneration;locating=true;locationError=null;renderPlaces();
 navigator.geolocation.getCurrentPosition(position=>{
  if(generation!==locationGeneration||document.hidden)return;locating=false;
  const fix={id:'current',name:'Current location',lat:position.coords.latitude,lon:position.coords.longitude,fixed:Math.floor(position.timestamp/1000)};
  if(!validPoint(fix)){locationError='Location returned an invalid fix. Try again.';renderPlaces();return;}
  book.current=fix;book.query='';selectPlace('current');
 },e=>{if(generation!==locationGeneration)return;locating=false;locationError=e.code===1?'Location permission is blocked. Allow location in this site’s browser permissions, then tap Current location again.':e.code===3?'Location timed out. Check that location is enabled, then tap Current location to retry.':'Location is unavailable. Enable location services, then tap Current location to retry.';renderPlaces();},{enableHighAccuracy:false,timeout:25000,maximumAge:60000});
}
function renderSources(){
 const data=radar.details(),now=nowSeconds();const rows=[['Forecast',forecast?forecastFreshness(forecast,now)+(forecastError?' · refresh failed':''):forecastError||'Not loaded'],['Fetched',stamp(forecast?.fetched)],['Valid through',stamp(forecast?.hours.at(-1)?.t)],['Place',`${point.name} · ${point.lat.toFixed(4)}, ${point.lon.toFixed(4)}`]];
 if(book.selected==='current')rows.push(['Location fix',stamp(book.current?.fixed)]);
 rows.push(['Radar observed',stamp(data.observation)],['Radar fetched',stamp(data.fetched)],['MET updated',stamp(data.nowcast?.updated)],['MET fetched',stamp(data.nowcast?.fetched)],['MET coverage',data.nowcast?.coverage??'Not loaded']);
 if(forecastError)rows.push(['Forecast issue',forecastError]);if(data.warning)rows.push(['Radar issue',data.warning]);if(data.nowcastError)rows.push(['MET issue',data.nowcastError]);
 if(fullscreenIssue)rows.push(['Fullscreen issue',fullscreenIssue]);
 $('source-details').innerHTML=`<dl>${rows.map(([k,v])=>`<dt>${escape(k)}</dt><dd>${escape(v)}</dd>`).join('')}</dl>`;
 if(forecast){const a=document.createElement('a');a.href=forecastURL(point);a.target='_blank';a.rel='noreferrer';a.textContent='Forecast request';$('source-details').append(a);}
 if(data.url){const a=document.createElement('a');a.href=data.url;a.target='_blank';a.rel='noreferrer';a.textContent=' · Original radar image';$('source-details').append(a);}
 renderHistory();
}
function renderHistory(){const el=$('history'),list=snapshots(point);el.replaceChildren();if(list.length<2){el.textContent='No earlier distinct forecast saved for this place. Comparisons appear after the provider changes its data.';return;}
 const previous=list.at(-2),latest=list.at(-1),changes=compareForecasts(previous,latest);const p=document.createElement('p');p.textContent=`${stamp(previous.fetched)} → ${stamp(latest.fetched)}. Same valid times; actual saved forecasts, not observations.`;el.append(p);
 if(!changes.length){const p=document.createElement('p');p.textContent='No material changes at shared future times.';el.append(p);}
 for(const c of changes.slice(0,24)){const div=document.createElement('div');div.className='history-row';div.textContent=`${stamp(c.t-HOUR)}–${time(c.t)} · ${value(c.before.amount)} → ${value(c.after.amount)} mm · ${value(c.before.probability,0)} → ${value(c.after.probability,0)}% · temperature at ${time(c.t)}: ${value(c.before.temperature)} → ${value(c.after.temperature)}°C`;el.append(div);}
}
function openSettings(){closePlaces();renderSources();updateFullscreen();$('settings').showModal();}
function updateFullscreen(){const active=!!document.fullscreenElement;$('fullscreen-label').textContent=active?'Exit fullscreen':'Enter fullscreen';$('fullscreen').querySelector('[data-icon]').innerHTML=icon(active?'exitfullscreen':'fullscreen');$('fullscreen').setAttribute('aria-pressed',active);if(!document.fullscreenEnabled){$('fullscreen-label').textContent='Fullscreen unavailable';$('fullscreen-help').textContent='This browser does not support page fullscreen. Its Add to Home Screen option may offer a standalone window.';$('fullscreen').disabled=true;}}
async function toggleFullscreen(){try{if(document.fullscreenElement)await document.exitFullscreen();else if(document.fullscreenEnabled)await document.documentElement.requestFullscreen();else{notice('fullscreen-error','Fullscreen is unavailable in this browser.');return;}fullscreenIssue=null;notice('fullscreen-error',null);}catch(e){fullscreenIssue=`${e.name}: ${e.message}`;notice('fullscreen-error','Fullscreen could not open. Try Shift+F or the browser’s fullscreen command.');if($('settings').open)renderSources();}updateFullscreen();}
document.addEventListener('fullscreenchange',()=>{updateFullscreen();requestAnimationFrame(()=>{renderCharts();radar.draw();});});
function downloadBackup(){const blob=new Blob([JSON.stringify(exportBook(book),null,2)],{type:'application/json'}),url=URL.createObjectURL(blob),a=document.createElement('a');a.href=url;a.download='Cloudbreak-places-'+new Date().toISOString().slice(0,10)+'.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),30000);notice('backup-status','Backup exported. It contains saved places and any last actual location fix. Keep it private.');}
async function previewImport(file){incomingBackup=null;$('import-preview').replaceChildren();notice('backup-status',null);if(!file)return;
 try{if(file.size>500000)throw new Error('Backup is too large (maximum 500 KB)');const incoming=parseBackup(await file.text());incomingBackup=incoming;const text=document.createElement('p');text.textContent=`${incoming.places.length} saved place${incoming.places.length===1?'':'s'} in ${file.name}. Merge into this browser; existing names and selection stay active.`;const apply=document.createElement('button');apply.className='text-action';apply.textContent='Merge places';apply.onclick=()=>{try{book=mergeBooks(book,incomingBackup);persist();point=selectedPoint(book);renderPlaces();$('import-preview').replaceChildren();notice('backup-status','Places imported. Open the location menu to choose one.');incomingBackup=null;}catch(e){notice('backup-status',e.message);}};const cancel=document.createElement('button');cancel.className='text-action';cancel.textContent='Cancel';cancel.onclick=()=>{incomingBackup=null;$('import-preview').replaceChildren();};$('import-preview').append(text,apply,cancel);
 }catch(e){notice('backup-status',e.message);}
 $('import').value='';
}
$('place-toggle').onclick=()=>{$('places').hidden?openPlaces():closePlaces();};$('places-close').onclick=()=>{closePlaces();$('place-toggle').focus();};
$('place-search').oninput=e=>{editing=null;searchPlaces(e.target.value);renderPlaces();};$('current-location').onclick=currentLocation;
$('hour').onclick=()=>switchScale('hour');$('day').onclick=()=>switchScale('day');$('forecast-tab').onclick=()=>switchView('forecast');$('radar-tab').onclick=()=>switchView('radar');
$('previous-day').onclick=()=>browseDay(-1);$('next-day').onclick=()=>browseDay(1);$('return-now').onclick=goNow;
$('refresh').onclick=()=>{if(book.selected==='current')currentLocation();loadWeather();if(view==='radar')radar.load();};
$('settings-toggle').onclick=openSettings;$('settings-close').onclick=()=>$('settings').close();$('radar-info').onclick=()=>{openSettings();$('settings').querySelector('details').open=true;};
$('fullscreen').onclick=toggleFullscreen;$('export').onclick=downloadBackup;$('import').onchange=e=>previewImport(e.target.files[0]);
const fullscreenHelp=()=>showTooltip($('fullscreen-info'),$('fullscreen-help').textContent);
$('fullscreen-info').onclick=fullscreenHelp;$('fullscreen-info').onfocus=fullscreenHelp;$('fullscreen-info').onpointerenter=e=>{if(e.pointerType==='mouse')fullscreenHelp();};
$('settings').addEventListener('click',e=>{if(e.target===$('settings')){const r=$('settings').getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)$('settings').close();}});
document.addEventListener('pointerdown',e=>{if(!$('places').hidden&&!e.target.closest('#places')&&!e.target.closest('#place-toggle'))closePlaces();});
let resizeTimer;window.addEventListener('resize',()=>{clearTimeout(resizeTimer);resizeTimer=setTimeout(()=>{if(view==='forecast'){const index=$('rain-scroll').scrollLeft/cell;renderCharts();syncScroll(index*cell);}radar.draw();},150);});
document.addEventListener('visibilitychange',()=>{
 if(document.hidden){lastVisible=false;cancelForecast();radar.cancel();searchController?.abort();clearTimeout(queryTimer);locationGeneration++;locating=false;renderLocationStatus();}
 else if(!lastVisible){lastVisible=true;const hour=Math.floor(nowSeconds()/HOUR);if(hour!==lastHour){lastHour=hour;initialPosition=true;renderCharts();}loadWeather();if(view==='radar')radar.show(true);if(!$('places').hidden&&book.query.trim().length>=2)searchPlaces(book.query);}
});
window.addEventListener('online',()=>{loadWeather();if(view==='radar')radar.load();});
window.addEventListener('offline',()=>{if(forecast)notice('forecast-notice','Offline · showing your saved forecast.');});
setInterval(()=>{if(document.hidden)return;const hour=Math.floor(nowSeconds()/HOUR);if(hour!==lastHour){lastHour=hour;renderCharts();}renderLocationStatus();loadWeather();if(view==='radar')radar.load();},60000);
updateHeader();radar.setPoint(point);loadWeather();
renderLocationStatus();
if('serviceWorker'in navigator&&location.protocol!=='file:')navigator.serviceWorker.register('./sw.js',{scope:'./'}).catch(()=>{});
