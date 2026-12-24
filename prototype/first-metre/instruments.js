/* Original TLP instruments — foreground-only, silent until played. */
(function(){
'use strict';
const clamp=(v,a,b)=>Math.max(a,Math.min(b,v)),hz=n=>440*Math.pow(2,(n-69)/12);
const circular=r=>((r+Math.PI)%(2*Math.PI)+2*Math.PI)%(2*Math.PI);
function pitches(roll,pitch,yaw){return [roll,pitch,yaw].map(r=>hz(48+24*circular(r)/(2*Math.PI)))}
let rawAxes=null,rawG=null,scopeNote='OFF';
let ctx=null,master=null,epoch=0,gyro=null,gyroWanted=false,frame=0,roots=null,soundOwner=null;
const held=new Map(),sources=new Set(),voices=new Map();
const visible=new Map();
function audible(section){return !!roots&&!document.hidden&&visible.get(section)!==false&&!roots.roomOpen()}
function report(msg){if(roots)roots.status.textContent=msg}
function track(n){sources.add(n);n.onended=()=>sources.delete(n);return n}
function setParam(p,value,t,tau=.035){p.cancelScheduledValues(t);p.setTargetAtTime(value,t,tau)}
function stopNode(n,t){try{n.stop(t)}catch{}}
function resetDisplay(){
 if(!roots)return;
 roots.toggle.setAttribute('aria-pressed','false');roots.toggle.textContent='ON';
 roots.keyboard.querySelectorAll('.playing').forEach(n=>n.classList.remove('playing'));
 draw(false);
}
function stop(){
 epoch++;gyroWanted=false;cancelAnimationFrame(frame);frame=0;scopeNote='OFF';if(gyro?.node){try{gyro.node.port.postMessage({type:'stop'});gyro.node.disconnect()}catch{}}
 for(const n of sources)stopNode(n);sources.clear();held.clear();voices.clear();gyro=null;
 const old=ctx;ctx=null;master=null;soundOwner=null;
 if(old){try{old.close().catch(()=>{})}catch{}}
 resetDisplay();
}
function prepare(section){if(!audible(section))return false;if(soundOwner&&soundOwner!==section)stop();soundOwner=section;return true}
async function audio(section){
 if(!audible(section)||soundOwner!==section)return false;
 const token=epoch;
 try{
  if(!ctx){const AC=window.AudioContext||window.webkitAudioContext;if(!AC)throw Error('Audio unavailable');ctx=new AC();master=ctx.createGain();master.gain.value=.40;const limit=ctx.createDynamicsCompressor();limit.threshold.value=-13;limit.knee.value=7;limit.ratio.value=10;master.connect(limit).connect(ctx.destination)}
  const current=ctx;if(current.state!=='running')await current.resume();
  return epoch===token&&ctx===current&&current.state==='running'&&audible(section);
 }catch(e){if(token===epoch){stop();report('Sound unavailable. Try again.')}return false}
}
function draw(live){
 if(!roots)return;const c=roots.canvas,g=c.getContext('2d');if(!g)return;
 const w=c.width,h=c.height;g.fillStyle='#0d1011';g.fillRect(0,0,w,h);
 g.lineWidth=.7;g.strokeStyle='#303637';g.beginPath();g.moveTo(9,h/2);g.lineTo(w-9,h/2);g.moveTo(w/2,18);g.lineTo(w/2,h-18);
 for(let i=1;i<10;i++){const x=10+i*(w-20)/10;g.moveTo(x,h-8);g.lineTo(x,h-12)}
 for(let i=1;i<6;i++){const y=18+i*(h-36)/6;g.moveTo(8,y);g.lineTo(12,y)}
 g.stroke();
 g.font='8px monospace';g.fillStyle='#939a98';g.fillText('GYRE / III',9,12);
 g.textAlign='right';g.fillText(live?'LIVE':scopeNote,w-10,12);g.textAlign='left';
 if(live&&gyro){const data=gyro.data;gyro.analyser.getByteTimeDomainData(data);
  function trace(){g.beginPath();for(let i=0;i<data.length;i++){const x=13+i*(w-26)/(data.length-1),y=h/2+(data[i]-128)*(h-30)/256;i?g.lineTo(x,y):g.moveTo(x,y)}g.stroke()}
  g.strokeStyle='#a8afab40';g.lineWidth=3;trace();g.strokeStyle='#e3e7df';g.lineWidth=1;trace();
 }
}
function tick(){if(!gyro||!audible('gyre')){if(gyro)stop();return}draw(true);frame=requestAnimationFrame(tick)}
function endGyre(){stop()}
async function toggleGyre(){
 if(gyroWanted||gyro){endGyre();return}
 if(!prepare('gyre'))return;
 if(window.TLPNative?.dispatch&&window.TLPCapabilities?.gyreRawMotion!==true){stop();scopeNote='MOTION UPDATE NEEDED';draw(false);report('Gyre needs the raw three-axis native sensor update.');return}
 if(!rawAxes||rawG===null){stop();scopeNote='WAITING FOR SENSORS';draw(false);report('Gyre needs motion and acceleration data.');return}
 gyroWanted=true;const token=epoch;
 if(!await audio('gyre')||!gyroWanted||token!==epoch){if(token===epoch)gyroWanted=false;return}
 const current=ctx;
 try{
  if(!current.audioWorklet||typeof AudioWorkletNode==='undefined')throw Error('AudioWorklet unavailable');
  await current.audioWorklet.addModule('gyre-tones-worklet.js');
  if(token!==epoch||!gyroWanted||ctx!==current||!audible('gyre'))return;
  const node=new AudioWorkletNode(current,'tlp-gyre-tones',{numberOfInputs:0,numberOfOutputs:1,outputChannelCount:[2]});
  const analyser=current.createAnalyser();analyser.fftSize=512;
  node.connect(analyser).connect(current.destination); // original compression is in the worklet, not organ limiter
  gyro={node,analyser,data:new Uint8Array(analyser.fftSize)};
  node.port.postMessage({type:'motion',axes:rawAxes});
  node.port.postMessage({type:'accel',g:rawG});
  roots.toggle.textContent='OFF';roots.toggle.setAttribute('aria-pressed','true');report('Gyre on.');tick();
 }catch(e){if(token===epoch){stop();scopeNote='AUDIO UNAVAILABLE';draw(false);report('Gyre audio unavailable. Try again.')}}
}
function gyreMotion(roll,pitch,yaw){
 const axes=[roll,pitch,yaw];if(!axes.every(Number.isFinite))return;
 rawAxes=axes;
 if(gyro&&audible('gyre'))gyro.node.port.postMessage({type:'motion',axes});
}
function gyreAccel(g){
 if(!Number.isFinite(g)||g<0)return;rawG=g;
 if(gyro&&audible('gyre'))gyro.node.port.postMessage({type:'accel',g});
}
function orientation(beta,gamma){/* landscape shaping must never feed Gyre */}
function browserMotion(e){
 if(window.TLPNative?.dispatch||![e.alpha,e.beta,e.gamma].every(Number.isFinite))return;
 const a=e.alpha*Math.PI/360,b=e.beta*Math.PI/360,c=e.gamma*Math.PI/360;
 const ca=Math.cos(a),sa=Math.sin(a),cb=Math.cos(b),sb=Math.sin(b),cc=Math.cos(c),sc=Math.sin(c);
 const w=ca*cb*cc-sa*sb*sc,sign=w<0?-1:1;
 gyreMotion(sign*(ca*sb*cc-sa*cb*sc)*Math.PI,sign*(ca*cb*sc+sa*sb*cc)*Math.PI,sign*(sa*cb*cc+ca*sb*sc)*Math.PI);
}
function browserAccel(e){if(window.TLPNative?.dispatch)return;const a=e.accelerationIncludingGravity;if(a&&[a.x,a.y,a.z].every(Number.isFinite))gyreAccel(Math.hypot(a.x,a.y,a.z)/9.80665)}
/* Mellotron-style flute: every key is its own strip of tape. Fixed per-key detune, shared wow and
   flutter, breathy attack settling to hiss, gentle tape saturation, band-limited, and the tape runs
   out after about 8 seconds. Voice shape {a,b,env,el} is unchanged, so glide and release still work. */
let tapeKit=null;
function kit(){
 if(tapeKit&&tapeKit.ctx===ctx)return tapeKit;
 const real=new Float32Array([0,1,.38,.16,.07,.03]),imag=new Float32Array(real.length);
 const wave=ctx.createPeriodicWave(real,imag);
 const n=ctx.sampleRate*2,buf=ctx.createBuffer(1,n,ctx.sampleRate),d=buf.getChannelData(0);let q=1;for(let i=0;i<n;i++){q=(q*16807)%2147483647;d[i]=q/1073741823.5-1}
 const curve=new Float32Array(1024);for(let i=0;i<1024;i++){const x=i/511.5-1;curve[i]=Math.tanh(1.6*x)/Math.tanh(1.6)}
 return tapeKit={ctx,wave,noise:buf,curve};
}
function keyDetune(midi){const x=Math.sin(midi*12.9898)*43758.5453;return ((x-Math.floor(x))-.5)*12}
function tone(id,midi,el,short=false){
 if(!ctx)return;const k=kit(),t=ctx.currentTime,f=hz(midi);
 const env=ctx.createGain();env.gain.value=.0001;
 const sat=ctx.createWaveShaper();sat.curve=k.curve;
 const lp=ctx.createBiquadFilter();lp.type='lowpass';lp.frequency.value=5200;lp.Q.value=.4;
 const hp=ctx.createBiquadFilter();hp.type='highpass';hp.frequency.value=140;
 env.connect(sat).connect(lp).connect(hp).connect(master);
 const a=track(ctx.createOscillator());a.setPeriodicWave(k.wave);a.frequency.value=f;
 const b=track(ctx.createOscillator()),bGain=ctx.createGain();b.type='sine';b.frequency.value=f*2;bGain.gain.value=.05;
 const det=keyDetune(midi);a.detune.value=det;b.detune.value=det;
 const wow=track(ctx.createOscillator()),wowG=ctx.createGain();wow.frequency.value=.55+Math.random()*.2;wowG.gain.value=8;
 const flut=track(ctx.createOscillator()),flutG=ctx.createGain();flut.frequency.value=7+Math.random()*2;flutG.gain.value=2.6;
 for(const [o,g] of [[wow,wowG],[flut,flutG]]){o.connect(g);g.connect(a.detune);g.connect(b.detune)}
 const nz=track(ctx.createBufferSource());nz.buffer=k.noise;nz.loop=true;nz.playbackRate.value=.9+Math.random()*.2;
 const bp=ctx.createBiquadFilter();bp.type='bandpass';bp.frequency.value=Math.min(6000,f*3);bp.Q.value=1.2;
 const nG=ctx.createGain();nG.gain.setValueAtTime(0,t);nG.gain.linearRampToValueAtTime(.18,t+.03);nG.gain.setTargetAtTime(.07,t+.05,.12);
 nz.connect(bp).connect(nG).connect(env);
 a.connect(env);b.connect(bGain).connect(env);
 env.gain.setTargetAtTime(.17,t,.035);env.gain.setTargetAtTime(.19,t+.25,.6);env.gain.setTargetAtTime(.0001,t+7.6,.25);
 const nodes=[a,b,wow,flut,nz];nodes.forEach(n=>n.start(t));nodes.forEach(n=>stopNode(n,t+8.6));
 const v={a,b,env,el,extra:[wow,flut,nz]};voices.set(id,v);el.classList.add('playing');
 if(short){env.gain.cancelScheduledValues(t+.12);env.gain.setTargetAtTime(.0001,t+.14,.05);nodes.forEach(n=>stopNode(n,t+.5));voices.delete(id);setTimeout(()=>{if(![...voices.values()].some(x=>x.el===el))el.classList.remove('playing')},180)}
}
function release(id){
 const v=voices.get(id);if(!v||!ctx)return;voices.delete(id);const t=ctx.currentTime;
 setParam(v.env.gain,.0001,t,.06);[v.a,v.b,...(v.extra||[])].forEach(n=>stopNode(n,t+.4));
 if(![...voices.values()].some(x=>x.el===v.el))v.el.classList.remove('playing')
}
/* Continuous pitch glide: each finger keeps its oscillator pair and envelope
   until lift/cancel. Key centres define the vertical pitch contour. */
function pitchAt(y,anchors){
 if(y<=anchors[0].y)return anchors[0].midi;
 for(let i=1;i<anchors.length;i++){
  const a=anchors[i-1],b=anchors[i];
  if(y<=b.y)return a.midi+(b.midi-a.midi)*(y-a.y)/Math.max(.001,b.y-a.y);
 }
 return anchors[anchors.length-1].midi;
}
function keyAnchors(){
 return [...roots.keyboard.querySelectorAll('[data-midi]')].map(el=>{
  const r=el.getBoundingClientRect();return {el,midi:Number(el.dataset.midi),y:r.top+r.height/2};
 }).sort((a,b)=>a.y-b.y);
}
function slidePitch(contact,y){
 // Start at the exact tapped note, then smoothly converge to the actual
 // key-centre pitch contour over roughly one natural-key height.
 const distance=Math.abs(y-contact.startY);
 const correction=contact.offset*Math.max(0,1-distance/contact.blend);
 return clamp(pitchAt(y,contact.anchors)+correction,60,72);
}
function glideVoice(id,contact){
 const v=voices.get(id);if(!v||!ctx)return;
 const f=hz(contact.midi),t=ctx.currentTime;
 setParam(v.a.frequency,f,t,.009);setParam(v.b.frequency,f*2,t,.009);
 const el=contact.el;if(v.el!==el){
  const old=v.el;v.el=el;el.classList.add('playing');
  if(![...voices.values()].some(other=>other.el===old))old.classList.remove('playing');
 }
}
function beginKey(e,el){
 if(e.pointerType==='mouse'&&e.button!==0)return;
 if(!prepare('organ'))return;
 e.preventDefault();const id=e.pointerId;
 if(held.has(id))return;
 const anchors=keyAnchors(),midi=Number(el.dataset.midi),startY=e.clientY;
 const rect=roots.keyboard.getBoundingClientRect();
 const contact={el,midi,ready:false,anchors,startY,offset:midi-pitchAt(startY,anchors),blend:Math.max(1,rect.height/8),visited:false};
 held.set(id,contact);
 try{roots.keyboard.setPointerCapture(id)}catch{}
 const token=epoch;
 audio('organ').then(ok=>{
  if(!ok||token!==epoch||held.get(id)!==contact)return;
  contact.ready=true;
  if(!voices.has(id))tone(id,contact.midi,contact.el);
 });
}
function moveKey(e){
 const id=e.pointerId,contact=held.get(id);if(!contact)return;
 e.preventDefault();
 if(!Number.isFinite(e.clientY))return;
 // Retain the voice even when the finger briefly moves outside the keybed.
 // The pitch is bounded to the octave; no new attack until the next touch.
 contact.visited=contact.visited||Math.abs(e.clientY-contact.startY)>2;
 contact.midi=slidePitch(contact,e.clientY);
 contact.el=contact.anchors.reduce((best,a)=>Math.abs(a.midi-contact.midi)<Math.abs(best.midi-contact.midi)?a:best).el;
 glideVoice(id,contact);
}
function finishKey(e,cancel=false){
 const id=e.pointerId,contact=held.get(id);if(!contact)return;
 held.delete(id);
 if(voices.has(id)){release(id);return}
 if(!cancel&&!contact.ready&&!contact.visited){
  const token=epoch,el=contact.el,midi=contact.midi;
  audio('organ').then(ok=>{if(ok&&token===epoch)tone(Symbol(),midi,el,true)});
 }
}
async function drum(kind,el){
 if(!prepare('organ')||!await audio('organ'))return;
 const t=ctx.currentTime,env=ctx.createGain();env.connect(master);env.gain.value=.0001;
 if(kind==='kick'){
  const o=track(ctx.createOscillator());o.type='sine';o.frequency.setValueAtTime(190,t);o.frequency.exponentialRampToValueAtTime(44,t+.09);
  env.gain.setValueAtTime(.66,t);env.gain.exponentialRampToValueAtTime(.0001,t+.28);o.connect(env);o.start(t);o.stop(t+.3);
  // Short filtered beater transient, independent of the low body.
  const count=Math.ceil(ctx.sampleRate*.026),buf=ctx.createBuffer(1,count,ctx.sampleRate),samples=buf.getChannelData(0);for(let i=0;i<count;i++)samples[i]=Math.random()*2-1;
  const click=track(ctx.createBufferSource()),hp=ctx.createBiquadFilter(),cg=ctx.createGain();click.buffer=buf;hp.type='highpass';hp.frequency.value=2100;cg.gain.setValueAtTime(.23,t);cg.gain.exponentialRampToValueAtTime(.0001,t+.024);click.connect(hp).connect(cg).connect(master);click.start(t);click.stop(t+.026);
 }else{
  const length=Math.ceil(ctx.sampleRate*.20),buffer=ctx.createBuffer(1,length,ctx.sampleRate),arr=buffer.getChannelData(0);for(let i=0;i<length;i++)arr[i]=Math.random()*2-1;
  const noise=track(ctx.createBufferSource()),hp=ctx.createBiquadFilter();noise.buffer=buffer;hp.type='highpass';hp.frequency.value=1100;noise.connect(hp).connect(env);env.gain.setValueAtTime(.43,t);env.gain.exponentialRampToValueAtTime(.0001,t+.18);noise.start(t);noise.stop(t+.2);
  const o=track(ctx.createOscillator()),g=ctx.createGain();o.type='triangle';o.frequency.setValueAtTime(175,t);o.frequency.exponentialRampToValueAtTime(120,t+.06);g.gain.setValueAtTime(.16,t);g.gain.exponentialRampToValueAtTime(.0001,t+.09);o.connect(g).connect(master);o.start(t);o.stop(t+.10);
 }
 el.classList.add('playing');setTimeout(()=>el.classList.remove('playing'),110)
}
function init(roomOpen){
 const gyreSection=document.querySelector('#gyre-section'),organSection=document.querySelector('#organ-section');if(!gyreSection||!organSection)return;
 roots={gyreSection,organSection,roomOpen,toggle:gyreSection.querySelector('button'),canvas:gyreSection.querySelector('canvas'),keyboard:organSection.querySelector('.organ-keys'),status:document.querySelector('#instrument-sound-status')};
 roots.toggle.onclick=toggleGyre;draw(false);
 for(const el of roots.keyboard.querySelectorAll('[data-midi]')){
  const midi=Number(el.dataset.midi);
  el.addEventListener('pointerdown',e=>beginKey(e,el));
  el.addEventListener('click',e=>{if(e.detail===0&&!e.pointerType&&prepare('organ'))audio('organ').then(ok=>{if(ok)tone(Symbol(),midi,el,true)})});
 }
 roots.keyboard.addEventListener('pointermove',moveKey);
 roots.keyboard.addEventListener('pointerup',e=>finishKey(e));
 for(const name of ['pointercancel','lostpointercapture'])roots.keyboard.addEventListener(name,e=>finishKey(e,true));
 organSection.querySelectorAll('[data-drum]').forEach(el=>{
  // A secondary touch normally does not generate a click. Play on pointerdown,
  // not click, so drums work simultaneously with notes and with one another.
  el.addEventListener('pointerdown',e=>{
   if(e.pointerType==='mouse'&&e.button!==0)return;
   e.preventDefault();drum(el.dataset.drum,el);
  });
  el.addEventListener('click',e=>{if(e.detail===0&&!e.pointerType)drum(el.dataset.drum,el)});
 });
 if(window.IntersectionObserver){const io=new IntersectionObserver(entries=>{for(const e of entries){const k=e.target===gyreSection?'gyre':'organ';const v=e.intersectionRatio>=.38;visible.set(k,v);if(!v&&soundOwner===k)stop()}},{root:document.querySelector('#pipe'),threshold:[0,.38]});io.observe(gyreSection);io.observe(organSection)}
 document.addEventListener('visibilitychange',()=>{if(document.hidden)stop()});
 window.addEventListener('pagehide',stop);window.addEventListener('blur',stop);window.addEventListener('deviceorientation',browserMotion);window.addEventListener('devicemotion',browserAccel);
}
window.TLPInstruments={init,orientation,gyreMotion,gyreAccel,stop,pitches,hz};
})();