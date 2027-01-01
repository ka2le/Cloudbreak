import test from 'node:test';
import assert from 'node:assert/strict';
import {hourOnDate, amountType, dayStart, HOUR} from '../weather.js';

test('date drill-down preserves Stockholm time across the spring gap and partial final day',()=>{
  const key='2026-03-29',start=dayStart(key);
  const hours=[0,1,2,3].map(i=>({start:start+i*HOUR}));
  assert.equal(hourOnDate(hours,key,dayStart('2026-03-28')+2*HOUR),hours[2]);
  assert.equal(hourOnDate(hours,key,dayStart('2026-03-28')+8*HOUR),hours[3]);
  assert.equal(hourOnDate(hours,'2026-03-30',start),undefined);
});
test('a dry noon icon does not override precipitation from other hours',()=>{
  assert.equal(amountType({amount:1,rain:0,snow:1,noon:{code:0}}),'Snow');
  assert.equal(amountType({amount:2,rain:1,snow:1}),'Rain and snow');
  assert.equal(amountType({amount:null}),'Amount unavailable');
});
