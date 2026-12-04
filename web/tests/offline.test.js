import test from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFile} from 'node:fs/promises';
async function worker({offline=false}={}){
 const handlers={},keys=['cloudbreak-shell-%2FCloudbreak%2F-old','unrelated-app-shell'];const deleted=[];
 const saved=new Response('saved Cloudbreak shell');
 const context={URL,Response,encodeURIComponent,fetch:async()=>{if(offline)throw new TypeError('Offline');return new Response('fresh shell');},caches:{open:async()=>({addAll:async()=>{},put:async()=>{}}),keys:async()=>keys,delete:async key=>deleted.push(key),match:async()=>saved.clone()},self:{location:{origin:'https://ka2le.github.io'},registration:{scope:'https://ka2le.github.io/Cloudbreak/'},addEventListener:(name,fn)=>handlers[name]=fn,skipWaiting:async()=>{},clients:{claim:async()=>{}}}};
 vm.runInNewContext(await readFile(new URL('../sw.js',import.meta.url),'utf8'),context);return {handlers,deleted};
}
test('service worker intercepts only its project shell, never other Pages apps or provider requests',async()=>{
 const {handlers}=await worker();
 for(const url of ['https://ka2le.github.io/AnotherApp/','https://api.open-meteo.com/v1/forecast','https://ka2le.github.io/Cloudbreak/private-backup.json']){let intercepted=false;handlers.fetch({request:{method:'GET',url},respondWith:()=>intercepted=true});assert.equal(intercepted,false,url);}
});
test('offline project navigation returns the saved shell',async()=>{const {handlers}=await worker({offline:true});let result;handlers.fetch({request:{method:'GET',url:'https://ka2le.github.io/Cloudbreak/'},respondWith:v=>result=v,waitUntil:()=>{}});assert.equal(await (await result).text(),'saved Cloudbreak shell');});
test('worker activation only removes old caches from its own project path',async()=>{const {handlers,deleted}=await worker();let wait;handlers.activate({waitUntil:v=>wait=v});await wait;assert.deepEqual(deleted,['cloudbreak-shell-%2FCloudbreak%2F-old']);});
