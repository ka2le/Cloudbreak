import http from 'node:http';
import { readFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
const root=path.dirname(fileURLToPath(import.meta.url));
const types={'.html':'text/html','.js':'text/javascript','.css':'text/css','.svg':'image/svg+xml','.webmanifest':'application/manifest+json'};
http.createServer(async(req,res)=>{
  const url=new URL(req.url,'http://localhost');
  if(url.pathname==='/') {res.writeHead(302,{Location:'/Cloudbreak/'});return res.end();}
  if(!url.pathname.startsWith('/Cloudbreak/')) {res.writeHead(404);return res.end();}
  const name=decodeURIComponent(url.pathname.slice('/Cloudbreak/'.length))||'index.html';
  const file=path.resolve(root,name);
  if(!file.startsWith(root+path.sep)) {res.writeHead(403);return res.end();}
  try {const data=await readFile(file);res.writeHead(200,{'Content-Type':types[path.extname(file)]||'application/octet-stream','Cache-Control':'no-cache'});res.end(data);}
  catch {res.writeHead(404);res.end('Not found');}
}).listen(4347,'127.0.0.1',()=>console.log('Cloudbreak: http://127.0.0.1:4347/Cloudbreak/'));
