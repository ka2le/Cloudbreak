import assert from 'node:assert/strict';
import {openBrowser} from './browser-session.mjs';
const {browser,page}=await openBrowser({width:393,height:600});
const url=process.env.CLOUDBREAK_TEST_URL||'http://127.0.0.1:4347/Cloudbreak/';
try {
 await page.goto(url);await page.locator('#charts').waitFor({state:'visible',timeout:45000});
 await page.locator('.hour-cell').nth(18).click();
 await page.locator('#rain-scroll').evaluate(e=>e.focus({preventScroll:true}));
 await page.evaluate(()=>window.scrollTo(0,120));
 const snapshot=()=>page.evaluate(()=>({left:[...document.querySelectorAll('.chart-scroll')].map(e=>e.scrollLeft),selected:document.querySelector('.hour-cell.selected')?.dataset.index,top:window.scrollY}));
 const before=await snapshot();
 await page.keyboard.press('Shift+F');await page.waitForFunction(()=>!!document.fullscreenElement);
 await page.waitForFunction(({left,selected,top})=>document.querySelector('#rain-scroll').scrollLeft===left[0]&&document.querySelector('.hour-cell.selected')?.dataset.index===selected&&window.scrollY===top,before,{timeout:3000});
 await page.keyboard.press('Shift+F');await page.waitForFunction(()=>!document.fullscreenElement);
 assert.deepEqual(await snapshot(),before);
 await page.locator('#settings-toggle').click();
 await page.evaluate(()=>{document.documentElement.requestFullscreen=()=>Promise.reject(new DOMException('Test refusal','NotAllowedError'));});
 await page.locator('#fullscreen').click();
 await page.locator('#fullscreen-error').waitFor({state:'visible'});
 assert.equal(await page.locator('#fullscreen-label').textContent(),'Fullscreen');
 console.log('Passed: real Shift+F fullscreen entry/exit preserves selection, all chart offsets and vertical scroll; injected refusal remains visible and state stays inactive.');
} finally {await browser.close();}
