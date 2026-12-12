import assert from 'node:assert/strict';
import {openBrowser} from './browser-session.mjs';
const {browser,page}=await openBrowser();
const url=process.env.CLOUDBREAK_TEST_URL||'http://127.0.0.1:4347/Cloudbreak/';
try {
 await page.goto(url);await page.locator('#charts').waitFor({state:'visible',timeout:45000});
 const base=page.url();
 await page.locator('#settings-toggle').click();await page.waitForFunction(()=>history.state?.kind==='settings');
 await page.goBack();await page.locator('#settings').waitFor({state:'hidden'});assert.equal(page.url(),base);
 await page.locator('#place-toggle').click();await page.getByRole('button',{name:'Rename Uppsala',exact:true}).click();
 await page.locator('[data-place-action=name]').fill('');
 await page.goBack();await page.locator('[data-place-action=name]').waitFor({state:'hidden'});assert.equal(await page.locator('#places').isVisible(),true);
 await page.goBack();await page.locator('#places').waitFor({state:'hidden'});assert.equal(page.url(),base);
 await page.locator('#settings-toggle').click();await page.locator('#settings-places').click();
 assert.equal(await page.locator('#places').isVisible(),true);await page.goBack();await page.locator('#places').waitFor({state:'hidden'});
 await page.locator('#settings-places').waitFor({state:'visible'});
 await page.locator('[data-open-sheet=sources]').click();
 await page.locator('[data-open-sheet=about]').click();await page.goBack();
 await page.locator('#sheet-back').click();await page.locator('#settings-places').waitFor({state:'visible'});
 await page.goBack();await page.locator('#settings').waitFor({state:'hidden'});
 await page.locator('#place-toggle').click();await page.locator('#settings-toggle').click();
 assert.equal(await page.locator('#settings').isVisible(),false);await page.locator('#settings-toggle').click();
 await page.waitForFunction(()=>history.state?.kind==='settings');await page.goBack();await page.locator('#settings').waitFor({state:'hidden'});
 await page.locator('#place-toggle').click();await page.getByRole('button',{name:'Rename Uppsala',exact:true}).click();assert.equal(await page.locator('[data-place-action=name]').inputValue(),'');
 console.log('Passed: browser Back closes Settings, first exits rename then closes Places, preserves blank draft, and retains context through Settings ↔ Places.');
} finally {await browser.close();}
