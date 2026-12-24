/* Run with node tools/check-pub.cjs. Drive the real carousel clock, gestures,
   gravity and opening bridge, replacing only the raster operations. */
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');
const assert = require('node:assert/strict');
const root = path.join(__dirname, '..', 'prototype', 'first-metre');
const source = fs.readFileSync(path.join(root, 'pub-v05.js'), 'utf8');
assert.ok(fs.statSync(path.join(root, 'assets/ale-macro.webp')).size);
function session(hz) {
  let now = 1100, frame, pub, gravityRemoved = false;
  const events = {}, calls = [], room = {hidden:false};
  const canvas = new Proxy({}, {get: (_,key) => key.startsWith('create')
    ? () => ({addColorStop(){}}) : () => {}});
  function element(tag) {
    const el = {clientWidth:360, clientHeight:640, style:{}, dataset:{},
      setAttribute(){}, append(){}, closest:()=>room, isConnected:true,
      getContext:()=>canvas, remove(){this.isConnected=false},
      addEventListener(k,fn){events[k]=fn}};
    return el;
  }
  const services=['spotify','bandcamp','nts','soundcloud'];
  const env = {document:{createElement:element,head:element()}, devicePixelRatio:2,
    Image: class {}, performance:{now:()=>now}, requestAnimationFrame(fn){frame=fn},
    setTimeout(){}, addEventListener(){}, removeEventListener(){gravityRemoved=true},
    __tlpPubDebug:true, TLPCapabilities:{musicServices:services}};
  env.window=env;
  vm.runInNewContext(source.replace('function drawGlass(o){',
    'function drawGlass(o){ window.drawn.push(o);'), env);
  env.TLPPub.mount({append(el){pub=el}}, services.map(s=>[s,s]),
    (_,args)=>{calls.push(args.service);return true});
  function run(seconds, angle=0) {
    env.TLPPub._gravity(-9.81*Math.sin(angle),9.81*Math.cos(angle));
    for (let i=0;i<Math.round(hz*seconds);i++) {
      now+=1000/hz;
      env.drawn=[];
      frame(now);
      for (const o of env.drawn) {
        if (!o.front) assert.equal(o.a,0,'tilt leaked into '+o.id);
      }
    }
    return pub.dataset.state.split(' ').map(Number);
  }
  const pointer=(event,x)=>events[event]({target:{closest:()=>null},clientX:x,clientY:280});
  function swipe(n) {
    pointer('pointerdown',240);
    pointer('pointermove',240-n*198);
    pointer('pointermove',240-n*198);
    pointer('pointerup',240-n*198);
  }
  assert.equal(run(.05)[0],0);
  const filling=run(.75,1.5);
  assert.ok(filling[0]>0 && filling[0]<.58);
  assert.equal(filling[2],0);
  assert.equal(filling[5],0);
  assert.equal(run(1.4,1.5)[0],.58,'a pre-tilted device must not drain the new drink');
  run(.35);
  const partial=run(.65,1.23);
  assert.ok(partial[0]>.02 && partial[0]<.58);
  pointer('pointerdown',240);
  pointer('pointermove',80);
  const parked=run(1.8,1.7);
  assert.equal(parked[0],0,'no pour before settling');
  assert.equal(parked[5],0);
  pointer('pointermove',80);
  pointer('pointerup',80);
  assert.equal(run(2.7)[0],.78);
  const teku=run(.6,-.5);
  assert.ok(teku[2]<-.4);
  swipe(-1);
  assert.equal(run(.35)[0],partial[0],'preserve a partly drunk glass');
  for (const [i,vol] of [[1,teku[0]],[2,.8],[3,.8],[4,.8]]) {
    swipe(1);
    const state=run(2.2);
    assert.equal(state[3],i);
    assert.equal(state[0],vol);
    if (i===4) assert.equal(state[1],0,'water has no head');
  }
  assert.deepEqual(calls,[]);
  swipe(1);run(.4);
  run(4.5,2.4);
  assert.deepEqual(calls,['spotify'],'drinking opens the selected service once');
  room.hidden=true;
  run(.05);
  assert.equal(pub.isConnected,false);
  assert.ok(gravityRemoved);
}
for(const hz of [30,60]) session(hz);
console.log('Pub checks passed at 30 and 60 Hz');
