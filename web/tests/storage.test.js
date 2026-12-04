import test from 'node:test';
import assert from 'node:assert/strict';
import {validateBook,parseBackup,exportBook,mergeBooks,DEFAULT_PLACE,fetchJSON,cachedResponse} from '../storage.js';
const book=()=>({places:[{...DEFAULT_PLACE}],selected:'uppsala',favourite:'uppsala',current:null,query:'Stock',drafts:{uppsala:''}});
test('portable backup retains custom names, place detail, favourite, last selection and unfinished drafts',()=>{const b=book();b.places[0].name='Home';b.places[0].detail='Uppsala County, Sweden';assert.deepEqual(parseBackup(JSON.stringify(exportBook(b))),b);});
test('import validates point ranges, IDs, foreign formats and empty books',()=>{assert.throws(()=>parseBackup('{"app":"Other","version":1}'));const b=book();b.places[0].lat=95;assert.throws(()=>validateBook(b));assert.throws(()=>validateBook({...book(),places:[]}));});
test('merging a backup deduplicates coordinates and preserves active selection and names',()=>{const b=book(),incoming=book();incoming.places[0].name='Renamed elsewhere';incoming.places.push({id:'s',name:'Stockholm',lat:59.3,lon:18.1});const merged=mergeBooks(b,incoming);assert.equal(merged.places.length,2);assert.equal(merged.places[0].name,'Uppsala');assert.equal(merged.selected,'uppsala');assert.equal(merged.query,'Stock');});
test('provider cache deduplicates requests, honors expiry and does not replace valid body after parse failure',async()=>{
 const records=new Map();globalThis.localStorage={getItem:k=>records.get(k)??null,setItem:(k,v)=>records.set(k,v)};
 const realFetch=globalThis.fetch;let calls=0;globalThis.fetch=async()=>{calls++;return new Response(JSON.stringify({ok:true}),{status:200,headers:{Expires:new Date(Date.now()+3600000).toUTCString()}});};
 try{const url='https://api.met.no/example-test';await Promise.all([fetchJSON(url,{ttl:1}),fetchJSON(url,{ttl:1})]);assert.equal(calls,1);await fetchJSON(url,{ttl:1});assert.equal(calls,1);assert.ok(cachedResponse(url).expires>Date.now()/1000+3500);await assert.rejects(fetchJSON('https://api.open-meteo.com/invalid-test',{validate:()=>{throw new Error('schema');}}));assert.equal(cachedResponse('https://api.open-meteo.com/invalid-test'),null);}finally{globalThis.fetch=realFetch;}
});
test('returning to a place can start a new request while its cancelled predecessor finishes',async()=>{
 const realFetch=globalThis.fetch;let calls=0,finishOld;
 globalThis.fetch=async(_url,{signal})=>{calls++;if(calls===1)return new Promise((_resolve,reject)=>{finishOld=()=>reject(new DOMException('Aborted','AbortError'));});assert.equal(signal.aborted,false);return new Response('{"fresh":true}');};
 try{const c=new AbortController(),url='https://api.open-meteo.com/cancel-test';const old=fetchJSON(url,{signal:c.signal});c.abort();const newRequest=fetchJSON(url,{signal:new AbortController().signal});finishOld();await assert.rejects(old,{name:'AbortError'});assert.equal((await newRequest).data.fresh,true);assert.equal(calls,2);}finally{globalThis.fetch=realFetch;}
});
