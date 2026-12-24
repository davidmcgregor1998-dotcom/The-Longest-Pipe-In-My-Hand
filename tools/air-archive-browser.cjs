const {chromium}=require('playwright-core'),assert=require('node:assert/strict');
(async()=>{
 const browser=await chromium.launch({channel:'chrome',headless:true,args:['--allow-file-access-from-files','--autoplay-policy=no-user-gesture-required']});
 try{
 const p=await browser.newPage({viewport:{width:349,height:621},deviceScaleFactor:1});
 p.setDefaultTimeout(6000);
 p.on('pageerror',e=>console.error('PAGE ERROR',e.message));
 await p.addInitScript(()=>{
  const realFetch=window.fetch;
  window.__airTest=true;
  window.fetch=async function(path,...args){
   if(typeof path!=='string'||!path.startsWith('/airs/'))return realFetch(path,...args);
   if(path.endsWith('status.json'))return Response.json({parts:[1,2],busy:false});
   if(path.endsWith('catalogue.json'))return Response.json({entries:Array.from({length:778},(_,i)=>({
    part:i%2+1,id:'fixture'+i,sha256:'test',date:'2017-05-19T19:04:00Z',number:i+1,score:.6,
    duration:2,screened_seconds:2,title:'Window rehearsal '+(i+1)+'.m4a',midi:[{kind:'survey',path:'stub'}],
    label:'Some pitch evidence',windows:[],best:{start:.5,seconds:1.5,note_count:3,events:[{start:0,end:.3,note:61},{start:.5,end:.65,note:63},{start:.8,end:1.2,note:65}]}
   }))});
   const a=new ArrayBuffer(32044),v=new DataView(a);
   for(const [i,ch] of [[0,'RIFF'],[8,'WAVEfmt '],[36,'data']])Array.from(ch).forEach((c,j)=>v.setUint8(i+j,c.charCodeAt(0)));
   for(const [i,n]of [[4,32036],[16,16],[20,65537],[24,8000],[28,16000],[32,1048578],[40,32000]])v.setUint32(i,n,true);
   return new Response(a,{headers:{'Content-Type':'audio/wav'}});
  };
 });
 await p.goto('file://'+process.cwd()+'/prototype/first-metre/home-v05.html');
 const sheet=p.locator('[data-music-target=airs]'),btn=id=>p.locator('[data-b='+id+']');
 await sheet.click();await btn('window').click();await p.waitForTimeout(250);
 assert.ok(await p.locator('audio').evaluate(a=>a.currentTime>=.5));
 await btn('star').click();
 const first=await btn('title').textContent();
 await p.screenshot({path:'score-library.png'});
 await btn('summon').click();assert.notEqual(first,await btn('title').textContent());
 await btn('browse').click();assert.match(await btn('hits').textContent(),/778/);
 await p.locator('input[type=search]').last().fill('Window rehearsal 778');
 await btn('rows').locator('button').first().click();
 assert.match(await btn('title').textContent(),/778/);
 await p.locator('#back').click();await sheet.click();await btn('stars').click();
 assert.equal(await btn('rows').locator('span').first().textContent(),'★ '+first);
 await btn('games').click();await p.locator('.air-return').click();
 await btn('browse').click();await p.screenshot({path:'score-catalogue.png'});
 console.log('Archive QA passed');
 }finally{await browser.close()}
})();
