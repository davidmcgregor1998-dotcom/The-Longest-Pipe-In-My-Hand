const {chromium}=require('playwright-core'),assert=require('node:assert/strict');
const fs=require('node:fs');
(async()=>{
 const browser=await chromium.launch({channel:'chrome',headless:true,args:['--allow-file-access-from-files','--autoplay-policy=no-user-gesture-required']});
 try{
 const p=await browser.newPage({viewport:{width:349,height:621},deviceScaleFactor:1});
 p.setDefaultTimeout(6000);
 p.on('pageerror',e=>console.error('PAGE ERROR',e.message));
 await p.goto('file://'+process.cwd()+'/prototype/first-metre/home-v05.html');
 const sheet=p.locator('[data-music-target=airs]');
 const btn=id=>p.locator('.airs [data-id='+id+']');
 await sheet.scrollIntoViewIfNeeded();
 await p.waitForTimeout(500);
 await p.screenshot({path:'score-pipe.png'});
 await sheet.click();
 await btn('play').click();
 await p.waitForTimeout(360);
 await p.screenshot({path:'score-tune.png'});
 assert.equal(await p.locator('.ink.sounding').count(),1);
 await btn('loop').click();
 await btn('keep').click();
 const first=await btn('score').getAttribute('aria-label');
 await btn('next').click();
 await btn('kept').click();
 assert.equal(await btn('score').getAttribute('aria-label'),first);
 await btn('library').click();
 const out=Buffer.alloc(44+8000*2*4);out.write('RIFF');out.writeUInt32LE(out.length-8,4);out.write('WAVEfmt ',8);
 out.writeUInt32LE(16,16);out.writeUInt16LE(1,20);out.writeUInt16LE(1,22);out.writeUInt32LE(8000,24);
 out.writeUInt32LE(16000,28);out.writeUInt16LE(2,32);out.writeUInt16LE(16,34);out.write('data',36);out.writeUInt32LE(out.length-44,40);
 for(const [i,m] of [57,60,62,64,62,60,57].entries()){
  for(let j=0;j<2800;j++)out.writeInt16LE(Math.round(12000*Math.sin(j*2*Math.PI*440*2**((m-69)/12)/8000)),44+(8000+3200*i+j)*2);
 }
 await p.locator('.air-bank input').setInputFiles({name:'QA humming.m4a',mimeType:'audio/mp4',buffer:fs.readFileSync('tools/airs-test.m4a')});
 await p.waitForTimeout(1400);
 console.log('result',await p.locator('.air-status').textContent());
 await p.screenshot({path:'score-memo.png'});
 assert.equal(await btn('score').getAttribute('aria-label'),'A3, C4, D4, E4, D4, C4, A3');
 await btn('original').click();await p.waitForTimeout(220);
 await p.locator('#back').click();assert.equal(await p.locator('.airs').count(),0);
 await sheet.click();assert.equal(await btn('name').textContent(),'QA humming.m4a');
 await p.setViewportSize({width:300,height:510});
 await p.screenshot({path:'score-small.png'});
 console.log('Browser integration passed');
 }finally{await browser.close()}
})();
