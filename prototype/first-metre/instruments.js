/* Original TLP instruments — foreground-only, silent until played. */
(function(){
'use strict';
const clamp=(v,a,b)=>Math.max(a,Math.min(b,v)),hz=n=>440*Math.pow(2,(n-69)/12);
function pitches(beta,gamma,beta0=45,gamma0=0){
 const x=clamp(gamma-gamma0,-45,45),y=clamp(beta-beta0,-45,45);
 return [hz(45+x*.24),hz(52+y*.24),hz(57+(x-y)*.15)];
}
let ctx=null,master=null,epoch=0,gyro=null,gyroWanted=false,lastTilt=null,frame=0,roots=null,soundOwner=null;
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
 epoch++;gyroWanted=false;cancelAnimationFrame(frame);frame=0;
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
 g.textAlign='right';g.fillText(live?'LIVE':'OFF',w-10,12);g.textAlign='left';
 if(live&&gyro){const data=gyro.data;gyro.analyser.getByteTimeDomainData(data);
  function trace(){g.beginPath();for(let i=0;i<data.length;i++){const x=13+i*(w-26)/(data.length-1),y=h/2+(data[i]-128)*(h-30)/256;i?g.lineTo(x,y):g.moveTo(x,y)}g.stroke()}
  g.strokeStyle='#a8afab40';g.lineWidth=3;trace();g.strokeStyle='#e3e7df';g.lineWidth=1;trace();
 }
}
function tick(){if(!gyro||!audible('gyre')){if(gyro)stop();return}draw(true);frame=requestAnimationFrame(tick)}
function endGyre(){
 gyroWanted=false;
 if(gyro&&ctx){const t=ctx.currentTime;setParam(gyro.gain.gain,.0001,t,.025);for(const n of gyro.oscs)stopNode(n,t+.14)}
 gyro=null;cancelAnimationFrame(frame);frame=0;if(roots){roots.toggle.textContent='ON';roots.toggle.setAttribute('aria-pressed','false');draw(false)}
 const token=epoch;setTimeout(()=>{if(token===epoch&&soundOwner==='gyre'&&!gyroWanted)stop()},180);
}
async function toggleGyre(){
 if(gyroWanted||gyro){endGyre();return}
 if(!prepare('gyre'))return;
 gyroWanted=true;const token=epoch;
 if(!await audio('gyre')||!gyroWanted||token!==epoch){if(token===epoch)gyroWanted=false;return}
 if(gyro)return;
 const t=ctx.currentTime,bus=ctx.createGain();bus.gain.value=.0001;
 const filter=ctx.createBiquadFilter();filter.type='lowpass';filter.frequency.value=1500;filter.Q.value=.7;
 const analyser=ctx.createAnalyser();analyser.fftSize=512;
 bus.connect(filter).connect(analyser).connect(master);
 const base=lastTilt?{...lastTilt}:null,initial=pitches(45,0);
 const oscs=initial.map((f,i)=>{const o=track(ctx.createOscillator()),g=ctx.createGain();o.type=i===1?'triangle':'sine';o.frequency.value=f;g.gain.value=[.27,.15,.19][i];o.connect(g).connect(bus);o.start(t);return o});
 gyro={gain:bus,oscs,base,analyser,data:new Uint8Array(analyser.fftSize)};
 setParam(bus.gain,.66,t,.12);roots.toggle.textContent='OFF';roots.toggle.setAttribute('aria-pressed','true');report('Gyre on. Tilt to play.');tick();
}
function orientation(beta,gamma){
 if(!Number.isFinite(beta)||!Number.isFinite(gamma))return;
 lastTilt={beta,gamma};
 if(!gyro||!ctx||!audible('gyre'))return;
 if(!gyro.base)gyro.base={beta,gamma};
 const p=pitches(beta,gamma,gyro.base.beta,gyro.base.gamma),t=ctx.currentTime;
 p.forEach((f,i)=>setParam(gyro.oscs[i].frequency,f,t,.055));
}
function tone(id,midi,el,short=false){
 if(!ctx)return;const t=ctx.currentTime,f=hz(midi),env=ctx.createGain();env.gain.value=.0001;env.connect(master);
 const a=track(ctx.createOscillator()),b=track(ctx.createOscillator()),bGain=ctx.createGain();a.type='triangle';b.type='sine';a.frequency.value=f;b.frequency.value=f*2;bGain.gain.value=.15;a.connect(env);b.connect(bGain).connect(env);a.start(t);b.start(t);env.gain.setTargetAtTime(.19,t,.014);
 const v={a,b,env,el};voices.set(id,v);el.classList.add('playing');
 if(short){env.gain.setTargetAtTime(.0001,t+.13,.04);stopNode(a,t+.40);stopNode(b,t+.40);voices.delete(id);setTimeout(()=>{if(![...voices.values()].some(x=>x.el===el))el.classList.remove('playing')},160)}
}
function release(id){
 const v=voices.get(id);if(!v||!ctx)return;voices.delete(id);const t=ctx.currentTime;
 setParam(v.env.gain,.0001,t,.045);stopNode(v.a,t+.28);stopNode(v.b,t+.28);
 if(![...voices.values()].some(x=>x.el===v.el))v.el.classList.remove('playing')
}
function beginKey(e,el,midi){
 if(e.button!==0&&e.pointerType==='mouse')return;
 if(!prepare('organ'))return;e.preventDefault();const id=e.pointerId,token={el,midi};held.set(id,token);try{el.setPointerCapture(id)}catch{}
 audio('organ').then(ok=>{if(ok&&held.get(id)===token&&!voices.has(id))tone(id,midi,el)})
}
function finishKey(e,el,cancel=false){
 const id=e.pointerId,pending=held.get(id);held.delete(id);
 if(voices.has(id)){release(id);return}
 if(!cancel&&pending){const token=epoch;audio('organ').then(ok=>{if(ok&&token===epoch)tone(Symbol(),pending.midi,el,true)})}
}
async function drum(kind,el){
 if(!prepare('organ')||!await audio('organ'))return;
 const t=ctx.currentTime,env=ctx.createGain();env.connect(master);env.gain.value=.0001;
 if(kind==='kick'){
  const o=track(ctx.createOscillator());o.type='sine';o.frequency.setValueAtTime(145,t);o.frequency.exponentialRampToValueAtTime(44,t+.12);
  env.gain.setValueAtTime(.66,t);env.gain.exponentialRampToValueAtTime(.0001,t+.28);o.connect(env);o.start(t);o.stop(t+.3);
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
  el.addEventListener('pointerdown',e=>beginKey(e,el,midi));
  el.addEventListener('pointerup',e=>finishKey(e,el));
  for(const name of ['pointercancel','lostpointercapture'])el.addEventListener(name,e=>finishKey(e,el,true));
  el.addEventListener('click',e=>{if(e.detail===0&&prepare('organ'))audio('organ').then(ok=>{if(ok)tone(Symbol(),midi,el,true)})});
 }
 organSection.querySelectorAll('[data-drum]').forEach(el=>el.onclick=()=>drum(el.dataset.drum,el));
 if(window.IntersectionObserver){const io=new IntersectionObserver(entries=>{for(const e of entries){const k=e.target===gyreSection?'gyre':'organ';const v=e.intersectionRatio>=.38;visible.set(k,v);if(!v&&soundOwner===k)stop()}},{root:document.querySelector('#pipe'),threshold:[0,.38]});io.observe(gyreSection);io.observe(organSection)}
 document.addEventListener('visibilitychange',()=>{if(document.hidden)stop()});
 window.addEventListener('pagehide',stop);window.addEventListener('blur',stop);
}
window.TLPInstruments={init,orientation,stop,pitches,hz};
})();