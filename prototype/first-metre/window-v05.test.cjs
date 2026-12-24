// Run with node window-v05.test.cjs. No browser or dependencies required.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');
const source = fs.readFileSync(path.join(__dirname,'window-v05.js'),'utf8');
const events = {}, pending = [], frames = new Map();
let serial = 0, reduced = false, saved = null;
const window = {addEventListener(type,fn){events[type]=fn}};
const mq = {get matches(){return reduced},addEventListener(_,fn){events.reduce=fn}};
const document = {
  hidden:false,addEventListener:window.addEventListener,
  createElement(){return {style:{},setAttribute(){},addEventListener(){},getContext(){return null}}}
};
const sandbox = {
  window,document,matchMedia:()=>mq,
  requestAnimationFrame(fn){frames.set(++serial,fn);return serial},
  cancelAnimationFrame(id){frames.delete(id)},
  localStorage:{getItem:()=>saved,setItem(_,v){saved=v}},
  Image:class {set src(url){this.url=url;pending.push(this)}}
};
vm.runInNewContext(source,sandbox);
const {init,unlock,orient,source:current,math}=window.TLPWindow;
const root={clientWidth:288,clientHeight:512};
let fallback;
const land={classList:{add(){}},replaceChildren(el){fallback=el}};
const step=()=>new Promise(resolve=>setImmediate(resolve));
function flush(){
  let budget=100;
  while(frames.size){
    assert.ok(--budget>0,'camera must settle');
    for(const [id,fn] of frames){frames.delete(id);fn()}
  }
}
async function resolvePhoto(index){
  const name='assets/window-'+index+'.webp';
  const i=pending.findIndex(im=>im.url===name);
  assert.ok(i>=0,name);
  const im=pending.splice(i,1)[0];
  const asset=fs.readFileSync(path.join(__dirname,name));
  assert.equal(asset.toString('ascii',8,12),'WEBP');
  im.naturalWidth=index?1280:2400;im.naturalHeight=index?960:1046;
  im.onload();await step()
}
(async()=>{
  init(root,land,{getContext(){return null}});
  await resolvePhoto(0);
  assert.equal(current(),'assets/window-0.webp');
  const resting=fallback.style.transform;
  orient(30,28);flush();assert.notEqual(fallback.style.transform,resting);
  orient(30,28);assert.equal(frames.size,0);
  reduced=true;events.reduce();orient(15,35);flush();
  assert.equal(fallback.style.transform,resting);
  reduced=false;orient(65,-18);
  document.hidden=true;events.visibilitychange();assert.equal(frames.size,0);
  document.hidden=false;events.visibilitychange();flush();assert.equal(saved,'0');
  unlock();unlock();await resolvePhoto(2);await resolvePhoto(1);
  assert.equal(current(),'assets/window-2.webp','stale load must not replace new photo');
  unlock();await resolvePhoto(0);assert.equal(saved,'0');
  unlock();pending.shift().onerror();await step();
  assert.equal(pending.shift().url,'assets/window-pano.jpg');
  let tests=0;
  const centres=Array.from(source.matchAll(/centre:\[([\d.]+),([\d.]+)\]/g),m=>[+m[1],+m[2]]);
  assert.equal(centres.length,3);
  for(const [i,c] of centres.entries()){
    const ar=i?4/3:2400/1046;
    for(let w=35;w<=250;w+=5)for(const b of [-180,0,45,90,180])
    for(const g of [-180,-60,0,60,180])for(const u of [-.012,1.012])for(const v of [-.012,1.012]){
      const r=math.ray(u,v,w/100,...math.angle(b,g));
      const uv=math.photoUV(r,ar,w/100,c);
      assert.ok(r[2]>0&&uv.every(n=>n>.002&&n<.998),'photo bounds');
      tests++
    }
  }
  console.log(tests+' corner samples passed. Offline assets, CSS fallback, motion, resume and unlock checks passed.')
})().catch(e=>{console.error(e);process.exitCode=1});
