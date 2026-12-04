import {createRequire} from 'node:module';
import {mkdir} from 'node:fs/promises';
const require=createRequire(import.meta.url);
const {chromium}=require('C:/Users/kallek/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules/playwright');
export async function openBrowser(viewport={width:393,height:873}) {
 const browser=await chromium.launch({executablePath:'C:/Users/kallek/AppData/Local/ms-playwright/chromium-1255/chrome-win64/chrome.exe',headless:true});
 const context=await browser.newContext({viewport,deviceScaleFactor:1,locale:'en-GB',timezoneId:'Europe/Stockholm',acceptDownloads:true});
 const page=await context.newPage();
 return {browser,context,page};
}
if(process.argv[2]==='before') {
 const {browser,page}=await openBrowser();
 try {
  await page.goto(process.env.CLOUDBREAK_TEST_URL||'http://127.0.0.1:4347/Cloudbreak/');
  await page.locator('#charts').waitFor({state:'visible',timeout:45000});
  const dir=process.env.CLOUDBREAK_CAPTURE_DIR||'.tools/cloudbreak-web-parity/web-before';await mkdir(dir,{recursive:true});
  await page.screenshot({path:dir+'/hourly.png',fullPage:true});
  await page.locator('#settings-toggle').click();
  await page.screenshot({path:dir+'/settings.png',fullPage:true});
  console.log('Owned isolated Chromium: before captures saved');
 } finally {await browser.close();}
}
