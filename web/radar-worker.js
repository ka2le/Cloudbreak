const source=[0x0032ff,0x0046ff,0x005aff,0x006eff,0x0082ff,0x0096ff,0x00aaff,0x008000,0x008a00,0x009400,0x009e00,0x00a300,0x00a800,0x00ad00,0x00b200,0x0ad00a,0x0ada0a,0x0ae40a,0x0aee0a,0x0af80a,0xffff0f,0xfff60f,0xffee0f,0xffe50f,0xffdc0f,0xffc800,0xffb400,0xffa000,0xff8c00,0xff7800,0xff2323,0xff0f0f,0xff0000,0xeb0000,0xd70000,0xc30000,0xaf0000,0x9b0000,0x870000,0x730000,0xaf00af,0xb800b8,0xc100c1,0xca00ca];
const stops=[0x9bc8ad,0xacddf0,0x529fd7,0x2868b1,0x244e91];
const ramp=source.map((_,i)=>{const pos=i/(source.length-1)*4,j=Math.min(3,Math.floor(pos)),f=pos-j;return [16,8,0].map(shift=>Math.round(((stops[j]>>shift)&255)*(1-f)+((stops[j+1]>>shift)&255)*f));});
const colours=new Map(source.map((v,i)=>[v,ramp[i]]));
self.onmessage=async({data:{id,blob}})=>{
 try{
  const image=await createImageBitmap(blob);
  if(image.width!==471||image.height!==887){image.close();throw new Error('Radar geometry changed');}
  const canvas=new OffscreenCanvas(471,887),ctx=canvas.getContext('2d',{willReadFrequently:true});ctx.drawImage(image,0,0);image.close();
  const pixels=ctx.getImageData(0,0,471,887),a=pixels.data;
  for(let i=0;i<a.length;i+=4){if(a[i+3]!==255)continue;const c=colours.get((a[i]<<16)|(a[i+1]<<8)|a[i+2]);if(c){a[i]=c[0];a[i+1]=c[1];a[i+2]=c[2];}}
  ctx.putImageData(pixels,0,0);const bitmap=canvas.transferToImageBitmap();self.postMessage({id,bitmap},[bitmap]);
 }catch(e){self.postMessage({id,error:e.message});}
};
