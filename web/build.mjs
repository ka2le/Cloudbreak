import { mkdir, copyFile, readdir, rm } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
const root = path.dirname(fileURLToPath(import.meta.url));
const target = path.join(root, 'dist');
await rm(target, { recursive: true, force: true });
await mkdir(path.join(target, 'assets'), { recursive: true });
for (const name of ['index.html','style.css','app.js','language.js','weather.js','storage.js','icons.js','radar.js','radar-worker.js','sw.js','manifest.webmanifest']) {
  await copyFile(path.join(root, name), path.join(target, name));
}
for (const name of await readdir(path.join(root, 'assets'))) await copyFile(path.join(root, 'assets', name), path.join(target, 'assets', name));
await copyFile(path.join(root, '.nojekyll'), path.join(target, '.nojekyll'));
console.log('Built static Cloudbreak into web/dist. No environment variables or server runtime required.');
