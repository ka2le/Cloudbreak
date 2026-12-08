import test from 'node:test';
import assert from 'node:assert/strict';
import {PullRefreshGesture} from '../weather.js';
test('pull resistance, reversal, busy state and cached-refresh latch match native gesture',()=>{
 const g=new PullRefreshGesture(); assert.equal(g.drag(80),false); assert.equal(g.distance,40);
 assert.equal(g.drag(-40),false); assert.equal(g.distance,20);
 assert.equal(g.drag(120),true); assert.equal(g.distance,0); assert.equal(g.drag(300),false);
 g.release(); assert.equal(g.drag(200,true),false); assert.equal(g.distance,0);
 assert.equal(g.drag(160),true); g.release(); assert.equal(g.triggered,false); assert.equal(g.distance,0);
});
