const test=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path');
const dir=path.join(__dirname,'../prototype/first-metre');
const {invent,detect,pitchName,games}=require(path.join(dir,'airs-v05.js'));
for(let k=0;k<500;k++){
 const a=invent();
 test.equal(a.notes.length,8);
 test.ok(games[a.game]);
 test.equal(a.notes.reduce((sum,n)=>sum+n.b,0),8);
 test.equal(a.notes.slice(0,4).reduce((sum,n)=>sum+n.b,0),4);
 for(const [i,n] of a.notes.entries()){
  test.ok(n.m>=55 && n.m<=83);
  test.ok(n.d>0);
  if(i)test.ok(Math.abs(n.t-a.notes[i-1].t-a.notes[i-1].d)<.0001);
 }
}
test.equal(pitchName(60),'C4');
const rate=8000;
const notes=[57,60,62,64,62,60,57];
function signal(ns,vibrato=0){
 const pcm=new Float32Array(rate*(1+ns.length*.4));
 ns.forEach((m,i)=>{
  let phase=0;
  for(let j=0;j<rate*.35;j++){
   const t=j/rate;
   phase+=Math.PI*2*440*2**((m-69+vibrato*Math.sin(t*31))/12)/rate;
   pcm[rate+i*3200+j]=.23*(Math.sin(phase)+.37*Math.sin(phase*2)+.14*Math.sin(phase*3));
  }
 });
 return pcm;
}
(async()=>{
 for(const v of [0,.24]){
  const a=await detect(signal(notes,v),rate);
  test.deepEqual(a.notes.map(n=>n.m),notes);
  test.ok(Math.abs(a.offset-1)<.05);
  test.ok(Math.abs(a.notes[3].t-1.2)<.05);
 }
 test.equal(await detect(new Float32Array(rate*3),rate),null);
 test.equal(await detect(signal([60,60,60,60,60]),rate),null);
 test.equal(await detect(signal(notes),rate,()=>true),null);
 const noise=Float32Array.from({length:rate*3},(_,i)=>Math.sin(i*i*.92813)*.2);
 test.equal(await detect(noise,rate),null);
 const html=fs.readFileSync(path.join(dir,'home-v05.html'),'utf8');
 test.match(html,/data-music-target="airs"/);
 test.match(html,/TLPAirLibrary\.mount\(body,dispatch\)/);
 test.match(html,/TLPAirs\.close\(\)/);
 console.log('Lost Airs: 500 tune structures, pitch, timing, silence, drone, noise, cancellation and wiring passed');
})();
