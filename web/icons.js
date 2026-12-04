import {describeWeather,weatherType} from './weather.js';
const paths={
 down:'<path d="m6 9 6 6 6-6"/>',left:'<path d="m14 6-6 6 6 6"/>',right:'<path d="m10 6 6 6-6 6"/>',close:'<path d="m6 6 12 12M6 18 18 6"/>',
 clock:'<circle cx="12" cy="12" r="8.5"/><path d="M12 7v5l3 2"/>',calendar:'<rect x="4" y="5" width="16" height="16" rx="3"/><path d="M8 3v4m8-4v4M4 10h16"/>',
 settings:'<circle cx="12" cy="12" r="3"/><circle cx="12" cy="12" r="8"/><path d="M12 2v2m0 16v2M2 12h2m16 0h2M4.93 4.93l1.41 1.41m11.32 11.32 1.41 1.41M4.93 19.07l1.41-1.41M17.66 6.34l1.41-1.41"/>',
 locate:'<circle cx="12" cy="12" r="8"/><path d="M12 1v4m0 14v4"/><circle cx="12" cy="12" r="2" fill="currentColor" stroke="none"/>',
 chart:'<path d="M3 20v-7m6 7V7m6 13v-9m6 9V3"/>',radar:'<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><path d="m12 12 7-8"/><circle cx="7" cy="14" r="1.4"/>',
 refresh:'<path d="M20 10a8 8 0 1 0-2 8M20 4v6h-6"/>',play:'<path d="m8 5 11 7-11 7Z" fill="currentColor" stroke="none"/>',pause:'<path d="M8 4v16M16 4v16"/>',latest:'<path d="m4 5 10 7L4 19ZM19 4v16"/>',
 star:'<path d="m12 2 3 6 7 1-5 5 1 7-6-3-6 3 1-7-5-5 7-1Z"/>',edit:'<path d="m15 4 5 5M4 15 16 3l5 5L9 20l-6 1Z"/>',trash:'<path d="M3 6h18M9 3h6m-10 3 1 15h12l1-15M10 10v7m4-7v7"/>',
 info:'<circle cx="12" cy="12" r="9"/><path d="M12 11v6m0-10v.2"/>',fullscreen:'<path d="M3 9V3h6m6 0h6v6m0 6v6h-6m-6 0H3v-6"/>',exitfullscreen:'<path d="M9 3v6H3m18 0h-6V3m0 18v-6h6M3 15h6v6"/>',
 sunrise:'<path d="M2 18h20M6 15a6 6 0 0 1 12 0M12 2v5m-8 3-2-2m18 2 2-2M9 5l3-3 3 3"/>',sunset:'<path d="M2 18h20M6 15a6 6 0 0 1 12 0M12 2v5m-8 3-2-2m18 2 2-2M9 4l3 3 3-3"/>',dusk:'<path d="M18 18A9 9 0 0 1 7 4a9 9 0 1 0 11 14Z"/>',check:'<path d="m5 12 4 4L19 6"/>'
};
export const icon=(name)=>`<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name]||paths.info}</svg>`;
export function hydrateIcons(root=document) {for(const el of root.querySelectorAll('[data-icon]'))el.innerHTML=icon(el.dataset.icon);}
// Coordinates and palette follow Android Ui.kt drawWeatherSymbol.
const cloud='<path stroke="#cbd5de" d="M7 22C1 22 1 14 6 13C6 6 15 3 20 8C24 8 26 10 26 13C33 13 32 22 26 22Z"/>';
const flake=x=>`<path stroke="#f1f6fa" stroke-width="1.2" d="M${x-3.7} 27.5h7.4m-5.55-3.2 3.7 6.4m0-6.4-3.7 6.4"/>`;
export function weatherIcon(b) {
 const type=weatherType(b),phase=['rain','snow','mixed'].includes(type)?type:null;
 const known=[0,1,2,3,45,48,51,53,55,56,57,61,63,65,66,67,71,73,75,77,80,81,82,85,86,95,96,97,99].includes(b.code);
 let p='';
 if(!known&&!phase)p='<path stroke="#8ea9bc" d="M11 16h10"/>';
 else {
  if([0,1,2].includes(b.code)&&!phase){
   const x=b.code===0?16:22,y=b.code===0?16:10;
   if(b.isDay===1){p=`<circle cx="${x}" cy="${y}" r="5" fill="#e6c47f" stroke="none"/>`;
    for(let i=0;i<8;i++){const a=i*Math.PI/4;p+=`<path stroke="#e6c47f" stroke-width="1.4" d="M${x+7*Math.cos(a)} ${y+7*Math.sin(a)}L${x+9*Math.cos(a)} ${y+9*Math.sin(a)}"/>`;}}
   else if(b.isDay===0)p=`<circle cx="${x}" cy="${y}" r="6" fill="#f1f6fa" stroke="none"/><circle cx="${x+3}" cy="${y-2}" r="5.5" fill="#161f24" stroke="none"/>`;
   else p=`<circle cx="${x}" cy="${y}" r="5"/>`;
  }
  if(b.code!==0||phase)p+=cloud;
  if(phase==='rain')p+='<path stroke="#4da3e3" stroke-width="1.8" d="m9 25-2 4m9-4-2 4m9-4-2 4"/>';
  if(phase==='snow')p+=[8,16,24].map(flake).join('');
  if(phase==='mixed')p+='<path stroke="#4da3e3" stroke-width="1.8" d="m9 25-2 5m18-5-2 5"/>'+flake(16);
  if([45,48].includes(b.code)&&!phase)p+=b.code===48?'<path stroke="#8ea9bc" d="M4 25.5h7m10 0h7M4 29.5h7m10 0h7"/>'+flake(16):'<path stroke="#8ea9bc" d="M6 25.5h20M4 29.5h13m3 0h8"/>';
  if(b.code>=95)p+='<path fill="#e6c47f" stroke="none" d="m17 20-6 7h5l-3 5 10-8h-5l3-4Z"/>';
 }
 return `<svg class="weather-icon" viewBox="0 0 32 32" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${p}</svg>`;
}
