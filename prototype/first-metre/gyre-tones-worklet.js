/* Gyre Lite: independent DSP port of the documented MobMuPlat factory tones settings.
   Original sound inspiration: Summer Embodiment by Yuna (@yunaa_sparasii).
   Raw Android rotation-vector inputs and accelerometer magnitude are required for parity. */
const TAU=2*Math.PI;
const wrap=(n,m)=>((n%m)+m)%m;
const hz=n=>440*Math.pow(2,(n-69)/12);
function frequency(radians){return hz(48+24*wrap(radians+Math.PI,TAU)/TAU)}
function rollover(x){return (wrap(x*32767+32768,65536)-32768)/32767}
// 19 Dec: walking set it off. Jolts within KNEE of 1 g (footsteps) are ignored; past that it grows as
// before, so a real shake still drives it. The level is then smoothed (~40 ms) so it never steps and clicks.
const KNEE=.5;
function calm(g){const d=g-1,e=Math.max(0,Math.abs(d)-KNEE);return 1+Math.sign(d)*e}
function bob(g){return calm(g)-.7}
class GyreTones extends AudioWorkletProcessor {
 constructor(){
  super();this.phase=[0,0,0];this.lp=[0,0,0];this.freq=[hz(60),hz(60),hz(60)];this.bob=.3;this.bobTo=.3;this.bobK=1-Math.exp(-1/(.04*sampleRate));
  this.coeff=Math.min(1,TAU*100*Math.pow(2,.455*7.3)/sampleRate);
  this.window=new Float64Array(1024);this.history=new Float64Array(1024);this.pos=0;this.count=0;this.comp=1;this.target=1;this.step=0;this.ramp=0;
  for(let i=0;i<1024;i++)this.window[i]=(1-Math.cos(TAU*i/1024))/1024;
  this.gate=0;this.gateStep=1/Math.max(1,Math.round(.003*sampleRate));this.play=true;
  this.port.onmessage=({data:d})=>{
   if(!d)return;
   if(d.type==='motion'&&Array.isArray(d.axes)&&d.axes.length===3&&d.axes.every(Number.isFinite))this.freq=d.axes.map(frequency);
   if(d.type==='accel'&&Number.isFinite(d.g)&&d.g>=0)this.bobTo=bob(d.g);
   if(d.type==='stop')this.play=false;
  };
 }
 process(_inputs,outputs){
  const out=outputs[0];if(!out?.length)return true;
  for(let i=0;i<out[0].length;i++){
   this.bob+=(this.bobTo-this.bob)*this.bobK;
   let sum=0;
   for(let k=0;k<3;k++){
    const p=this.phase[k];this.lp[k]+=this.coeff*(p-this.lp[k]);sum+=this.lp[k];this.phase[k]=wrap(p+this.freq[k]/sampleRate,1);
   }
   const clipped=rollover(sum*.3*this.bob); // drive .2 = unity
   this.history[this.pos]=clipped*clipped;this.pos=(this.pos+1)&1023;
   if(++this.count%256===0){
    let energy=0;for(let j=0;j<1024;j++)energy+=this.history[(this.pos+j)&1023]*this.window[j];
    const rms=Math.sqrt(energy);this.target=Math.pow(Math.min(1,.16/Math.max(.00001,rms)),.9);
    this.ramp=Math.max(1,Math.round(.006*sampleRate));this.step=(this.target-this.comp)/this.ramp;
   }
   if(this.ramp>0){this.comp+=this.step;if(--this.ramp===0)this.comp=this.target}
   this.gate=Math.max(0,Math.min(1,this.gate+(this.play?this.gateStep:-this.gateStep)));
   const s=clipped*this.comp*this.gate;for(const ch of out)ch[i]=s;
  }
  return this.play||this.gate>0;
 }
}
registerProcessor('tlp-gyre-tones',GyreTones);
