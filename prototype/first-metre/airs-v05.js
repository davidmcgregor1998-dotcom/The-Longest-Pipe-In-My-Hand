/* Lost Airs. Seconds and MIDI pitches, shared by the player and the pencil score.
   No recording leaves the device. The detector is deliberately single-voice. */
(function(){
'use strict';
const pick=a=>a[Math.floor(Math.random()*a.length)];
const games=[
 ['The missing singer','Hum the tune twice. On the third pass sing only in the gaps. Keep your answer and mute the tune.'],
 ['One lung','Sing it in one breath. Wherever you run out of air, put the snare.'],
 ['Wrong room','Sing it like a hymn through a bathroom door. Open the door on the highest note and let the bass in.'],
 ['The crossing','Keep the first three notes. Make the fourth feel like the ferry has just pulled away from the shore.'],
 ['Five mouths','Give each note to the next person in a circle. Alone, use five different voices. Let the breaths become the beat.'],
 ['The ground','Hold the first pitch as a drone. Play the tune against it. Turn the most uncomfortable interval into a chorus.'],
 ['Moustache trim','Speak a barber’s instruction to the rhythm. Put the stressed words on the low notes.'],
 ['Inflate','Every time the phrase comes round, double the length of one note. Stop when the tune becomes a chord.'],
 ['Answerphone','Leave a message for the person who made this tune. Sing the last sentence to them.'],
 ['Half remembered','Play it once. Wait twenty seconds. Sing it back into a voice memo. Keep the mistake you like best.'],
 ['A very small rave','Beatbox the rhythm with your teeth. Put a four-to-the-floor kick under it. Let one high note through.'],
 ['The understudy','Give the lowest note to a bass guitar. Replace every other note with a different pronunciation of the same word.'],
 ['Two pipers','Add a second voice one beat late. When the parts rub, stay there for a whole breath.'],
 ['The last train','Sing the phrase as a station announcement. Stretch the place name until the words disappear.'],
 ['Pocket overture','Use the first two notes for a knock at the door. Use the rest for what comes through it.'],
 ['Unison','Record three takes without headphones. Keep the moments where the voices slide apart.']
];
const nextGame=old=>(old+1+Math.floor(Math.random()*(games.length-1)))%games.length;
const pitchName=m=>['C','C♯','D','D♯','E','F','F♯','G','G♯','A','A♯','B'][m%12]+(Math.floor(m/12)-1);
const newId=()=>Date.now().toString(36)+'-'+Math.random().toString(36).slice(2,9);
function invent(){
 const [root,scale,mode]=pick([
  [62,[0,2,3,5,7,9,10],'D dorian'],[67,[0,2,4,5,7,9,10],'G mixolydian'],
  [64,[0,1,3,5,7,8,10],'E phrygian'],[65,[0,2,4,6,7,9,11],'F lydian'],
  [60,[0,2,4,7,9],'C pentatonic'],[69,[0,2,3,5,7,8,10],'A minor']
 ]);
 const phrases=[[0,2,1,3],[0,1,4,3],[2,1,0,-2],[0,-1,0,3],[0,3,4,2],[3,2,1,0],[0,-2,1,2]];
 const motif=pick(phrases),shift=pick([-2,-1,1,2]);
 const pitches=motif.concat([motif[0]+shift,motif[1]+shift,pick([-1,1,2]),0]);
 const rhythms=[[1,1,1,1],[1.5,.5,1,1],[.5,1,.5,2],[1,.5,1,1.5],[.5,.5,2,1],[2,.5,.5,1]];
 const first=pick(rhythms),beats=first.concat(pick([first,pick(rhythms)]));
 const bpm=pick([78,86,96,104,118,132]),beat=60/bpm;
 let t=0;
 const notes=pitches.map((p,i)=>{
  const m=root+scale[(p+scale.length)%scale.length]+12*Math.floor(p/scale.length);
  const note={m:m<57?m+12:m,t,d:beats[i]*beat,b:beats[i]};t+=note.d;return note;
 });
 return {id:newId(),notes,mode,bpm,game:Math.floor(Math.random()*games.length)};
}

// Normalised autocorrelation with a confidence floor. Prefer the earliest
// strong peak, which avoids reporting a subharmonic on periodic signals.
function pitch(samples,start,rate){
 const size=Math.round(.032*rate),max=Math.floor(rate/78),min=Math.floor(rate/850);
 if(start+size+max>=samples.length)return 0;
 let energy=0;
 for(let i=start;i<start+size;i++)energy+=samples[i]*samples[i];
 if(energy<size*.000045)return 0;
 const corr=new Float32Array(max+1);
 let peak=.83;
 for(let lag=min;lag<=max;lag++){
  let cross=0,energy2=0;
  for(let j=start;j<start+size;j++){
   const b=samples[j+lag];cross+=samples[j]*b;energy2+=b*b;
  }
  corr[lag]=2*cross/(energy+energy2);
 }
 for(let j=min+1;j<max;j++)if(corr[j]>peak&&corr[j]>=corr[j-1]&&corr[j]>corr[j+1])peak=corr[j];
 for(let j=min+1;j<max;j++){
  const a=corr[j-1],b=corr[j],c=corr[j+1];
  if(b<.83||b<peak*.94||b<a||b<=c)continue;
  const period=j+.5*(a-c)/(a-2*b+c);
  return Math.round(69+12*Math.log2(rate/period/440));
 }
 return 0;
}
function phrase(frames){
 // Bridge single-frame slips, retain stable notes and reject isolated drones.
 const clean=frames.map((p,i)=>i>0&&frames[i-1]===frames[i+1]?frames[i-1]:p);
 const events=[];
 for(let i=0;i<clean.length;){
  let j=i+1;while(clean[j]===clean[i])j++;
  if(clean[i]&&j-i>=5){
   const prev=events[events.length-1];
   if(prev&&prev.m===clean[i]&&i-prev.end<5)prev.end=j;
   else events.push({m:clean[i],start:i,end:j});
  }
  i=j;
 }
 let best=0,result=null;
 for(let i=0;i<events.length;i++){
  const run=[];let duration=0;
  for(let j=i;j<events.length&&j<i+10;j++){
   const n=events[j],prev=events[j-1];
   if(j>i&&(n.start-prev.end>26||Math.abs(n.m-prev.m)>12))break;
   if(n.end-events[i].start>500||n.end-n.start>125)break;
   run.push(n);duration+=n.end-n.start;
   const span=n.end-events[i].start,unique=new Set(run.map(v=>v.m)).size;
   if(run.length<4||unique<3||span<55||duration/span<.58)continue;
   const score=Math.min(duration,230)*duration/span+unique*7+run.length*2;
   if(score<=best)continue;
   best=score;
   result={offset:run[0].start*.02,notes:run.map(v=>({m:v.m,t:(v.start-run[0].start)*.02,d:(v.end-v.start)*.02}))};
  }
 }
 return result;
}
async function detect(pcm,rate,cancel=()=>false){
 const frames=[],hop=Math.round(rate*.02);
 for(let i=0;i<pcm.length;i+=hop){
  if(frames.length%100===0){
   if(cancel())return null;
   await new Promise(r=>setTimeout(r,0));
  }
  frames.push(pitch(pcm,i,rate));
 }
 return phrase(frames);
}
if(typeof module!=='undefined'&&module.exports){module.exports={invent,detect,phrase,games,pitchName};return}

const KEY='tlp.lostAirs.v1';
const endOf=air=>{const n=air.notes[air.notes.length-1];return n.t+n.d};
const clock=t=>Math.floor(t/60)+':'+String(Math.floor(t%60)).padStart(2,'0');
function score(air){
 const ns=air.notes,mid=ns.reduce((s,n)=>s+n.m,0)/ns.length;
 const shift=air.file?12*Math.round((71-mid)/12):0;
 const yOf=m=>{
  const p=m+shift;
  const degree=Math.floor(p/12)*7+[0,0,1,1,2,3,3,4,4,5,5,6][p%12];
  return 73-(degree-37)*5;
 };
 let svg='<svg viewBox="0 0 344 124" aria-hidden="true">';
 for(let j=0;j<5;j++)svg+='<path class="staff" d="M8 '+(33+j*10)+' Q177 '+(32.1+j*10)+' 336 '+(33.5+j*10)+'"/>';
 svg+='<path class="rule" d="M9 33v40M331 33v40M335 33v40"/>';
 if(air.bpm)svg+='<path class="rule" d="M171 33v40"/>';
 const centres=ns.map((n,i)=>air.bpm?29+156*Math.floor(i/4)+36*(i%4):25+i*291/(ns.length-1));
 ns.forEach((n,i)=>{
  const x=centres[i],y=yOf(n.m),up=y>52,stem=up?-1:1,sx=x-5*stem;
  const tip=y+stem*26;
  svg+='<g class="ink" data-note="'+i+'">';
  for(let l=83;l<=y;l+=10)svg+='<path d="M'+(x-10)+' '+l+'h20"/>';
  for(let l=23;l>=y;l-=10)svg+='<path d="M'+(x-10)+' '+l+'h20"/>';
  if(pitchName(n.m).includes('♯'))svg+='<text x="'+(x-12)+'" y="'+(y+5)+'" font-size="16">♯</text>';
  svg+='<ellipse cx="'+x+'" cy="'+y+'" rx="5.9" ry="4.1" transform="rotate(-22 '+x+' '+y+')" fill="'+(n.b===2?'none':'currentColor')+'"/>';
  if(n.b){
   svg+='<path d="M'+sx+' '+y+' V'+tip+'"/>';
   if(n.b===.5)svg+='<path fill="none" d="M'+sx+' '+tip+'q11 '+(-stem*6)+' 7 '+(-stem*14)+'"/>';
   if(n.b===1.5)svg+='<circle cx="'+(x+10)+'" cy="'+(y-3)+'" r="1.3"/>';
  }
  svg+='<text class="pitch" x="'+x+'" y="114">'+pitchName(n.m)+'</text></g>';
 });
 return svg+'</svg>';
}
let currentStop=()=>{},unmount=()=>{};
function mount(body){
 unmount();
 const room=body.closest('#room');
 room.dataset.airs='on';
 const el=document.createElement('div');el.className='airs';el.dataset.fog='off';
 el.innerHTML=`
  <div class="air-index"><button data-id="kept">Kept</button><button data-id="memos">My memos</button></div>
  <section class="leaf">
   <div class="source"><span data-id="origin"></span><span data-id="tempo"></span></div>
   <div data-id="name"></div>
   <div data-id="score" role="img"></div>
   <div class="transport">
    <button data-id="play">▶ Play</button><button data-id="loop" aria-pressed="false">Loop</button>
    <button data-id="keep">☆ Keep</button>
   </div>
   <button data-id="original" hidden>Hear the recording</button>
  </section>
  <button data-id="next"></button>
  <section class="exercise">
   <div><small>SONGWRITING GAME</small><button data-id="game">Change ↻</button></div>
   <h2 data-id="gameName"></h2><p data-id="prompt"></p>
  </section>
  <div class="air-index foot"><button data-id="new">Make a tune</button><button data-id="library">Add memos</button></div>
  <div class="air-bank" hidden>
   <h2>Voice memos</h2>
   <p>Choose up to 24 short recordings at a time. Try a solo hum, whistle or sung line. Each scan looks for one clear phrase per file. Speech can fool it.</p>
   <p>Up to 3 minutes and 12 MB each. Pitch sketches, filenames and timings stay in the Pipe. The audio stays in this session.</p>
   <input type="file" accept="audio/*" multiple hidden>
   <button data-id="files">Choose recordings…</button>
   <button data-id="cancel" hidden>Stop scan</button>
   <button data-id="remove" hidden>Forget this sketch</button>
  </div>
  <div class="air-status" role="status"></div>`;
 body.append(el);
 const $=id=>el.querySelector('[data-id="'+id+'"]');
 const bank=el.querySelector('.air-bank'),input=bank.querySelector('input'),status=el.querySelector('.air-status');
 let saved={kept:[],memos:[]};
 try{
  const parsed=JSON.parse(localStorage.getItem(KEY));
  if(parsed&&Array.isArray(parsed.kept)&&Array.isArray(parsed.memos))saved=parsed;
 }catch(_){}
 const persist=()=>{try{localStorage.setItem(KEY,JSON.stringify(saved));return true}
  catch(_){status.textContent='Storage full. Changes will last for this session only.';return false}};
 const clips=new Map();
 let ac=null,playing=false,loop=false,raf=0,sources=[],gone=false,batch=0,scanning=false;
 let lane=saved.memos.length?'memos':'new',air=lane==='new'?invent():pick(saved.memos);
 const has=()=>saved.kept.some(t=>t.id===air.id);
 function stop(){
  cancelAnimationFrame(raf);playing=false;
  for(const s of sources){try{s.stop()}catch(_){}}
  sources=[];el.querySelectorAll('.sounding').forEach(n=>n.classList.remove('sounding'));
  $('play').textContent='▶ Play';$('original').textContent='Hear the recording';
 }
 function tone(n,at){
  const osc=ac.createOscillator(),gain=ac.createGain();
  const hz=440*Math.pow(2,(n.m-69)/12),duration=n.d*.96;
  // Soft reed, with a short breath into each attack.
  osc.setPeriodicWave(ac.createPeriodicWave(new Float32Array(6),new Float32Array([0,1,.29,.18,.035,.056])));
  osc.frequency.setValueAtTime(hz*.994,at);osc.frequency.linearRampToValueAtTime(hz,at+.035);
  gain.gain.setValueAtTime(0,at);gain.gain.linearRampToValueAtTime(.155,at+.018);
  gain.gain.exponentialRampToValueAtTime(.078,at+duration*.78);
  gain.gain.linearRampToValueAtTime(0,at+duration+.035);
  osc.connect(gain).connect(ac.destination);osc.start(at);osc.stop(at+duration+.05);
  return osc;
 }
 function play(original=false){
  if(playing){stop();return}
  try{
   const Audio=window.AudioContext||window.webkitAudioContext;
   ac=ac||new Audio();ac.resume();
   const clip=original?clips.get(air.id):null;
   const length=clip?clip.duration:endOf(air);
   let start=ac.currentTime+.06,next=start;
   const ink=Array.from(el.querySelectorAll('.ink'));
   const cue=t=>{
    if(clip){const src=ac.createBufferSource();src.buffer=clip;src.connect(ac.destination);src.start(t);sources.push(src)}
    else for(const n of air.notes)sources.push(tone(n,t+n.t));
    next=t+length;
   };
   cue(start);playing=true;$('play').textContent='■ Stop';
   if(clip)$('original').textContent='Stop recording';
   const draw=()=>{
    if(!playing)return;
    const now=ac.currentTime;
    if(loop&&!clip&&next-now<.09){sources=sources.slice(-air.notes.length);cue(next)}
    if(now>=next+.045){stop();return}
    const t=now-start>=length&&loop&&!clip?(now-start)%length:now-start;
    air.notes.forEach((n,i)=>ink[i].classList.toggle('sounding',t>=n.t&&t<n.t+n.d));
    raf=requestAnimationFrame(draw);
   };
   draw();
  }catch(_){stop();status.textContent='Sound is unavailable. Try reopening the sheet.'}
 }
 function counts(){
  $('kept').textContent='Kept · '+saved.kept.length;
  $('memos').textContent='My memos · '+saved.memos.length;
  for(const id of ['kept','memos','new'])$(id).setAttribute('aria-pressed',String(lane===id));
  $('keep').textContent=has()?'★ Kept':'☆ Keep';
  $('keep').setAttribute('aria-pressed',String(has()));
  $('remove').hidden=!air.file;
 }
 function game(){
  const [title,instruction]=games[air.game];$('gameName').textContent=title;$('prompt').textContent=instruction;
 }
 function show(){
  stop();counts();game();
  const time=air.file;
  $('origin').textContent=time?'MEMO  /  '+clock(air.offset):'NEW AIR  /  4⁄4';
  $('tempo').textContent=time?'PITCH SKETCH':air.bpm+' BPM';
  $('name').textContent=time?air.file:air.mode;
  $('score').innerHTML=score(air);
  $('score').setAttribute('aria-label',air.notes.map(n=>pitchName(n.m)).join(', '));
  $('original').hidden=!clips.has(air.id);
  $('next').textContent=lane==='memos'?'Another memo →':lane==='kept'?'Next kept air →':'Another tune →';
  $('next').disabled=lane!=='new'&&saved[lane].length<2;
 }
 function choose(which){
  if(which!=='new'&&!saved[which].length){
   if(which==='memos'){bank.hidden=false;bank.scrollIntoView({block:'nearest'})}
   else status.textContent='Tap ☆ Keep on a tune to put it here.';
   return;
  }
  if(!scanning){bank.hidden=true;status.textContent=''}
  lane=which;
  if(which==='new')air=invent();
  else if(which==='kept')air=saved.kept[(saved.kept.findIndex(a=>a.id===air.id)+1)%saved.kept.length];
  else air=pick(saved.memos.filter(x=>x.id!==air.id))||saved.memos[0];
  show();room.scrollTop=0;
 }
 for(const id of ['kept','memos','new'])$(id).onclick=()=>choose(id);
 $('next').onclick=()=>choose(lane);
 $('play').onclick=()=>play();$('original').onclick=()=>play(true);
 $('loop').onclick=()=>{loop=!loop;$('loop').setAttribute('aria-pressed',String(loop));if(playing){stop();play()}};
 $('keep').onclick=()=>{
  if(has())saved.kept=saved.kept.filter(a=>a.id!==air.id);
  else saved.kept.unshift(air);
  if(lane==='kept'&&!has()){lane=air.file?'memos':'new';show()}
  persist();counts();
 };
 $('game').onclick=()=>{
  air.game=nextGame(air.game);
  for(const entry of [...saved.kept,...saved.memos])if(entry.id===air.id)entry.game=air.game;
  if(has()||air.file)persist();
  game();
 };
 $('library').onclick=()=>{
  bank.hidden=!bank.hidden;
  if(!bank.hidden)bank.scrollIntoView({block:'nearest'});
 };
 $('remove').onclick=()=>{
  if(!air.file)return;
  saved.memos=saved.memos.filter(e=>e.id!==air.id);saved.kept=saved.kept.filter(e=>e.id!==air.id);
  clips.delete(air.id);choose(saved.memos.length?'memos':'new');persist();
 };
 function busy(value){scanning=value;$('files').hidden=value;$('cancel').hidden=!value}
 $('files').onclick=()=>{stop();input.click()};
 $('cancel').onclick=()=>{batch++;busy(false);status.textContent='Scan stopped. Found tunes are in My memos.'};
 input.onchange=async()=>{
  const files=Array.from(input.files||[]);input.value='';
  if(!files.length)return;
  const token=++batch,cancelled=()=>gone||batch!==token;
  busy(true);stop();
  let found=0,skips=0,duplicate=0,first=null;
  for(const [i,file] of files.slice(0,24).entries()){
   if(cancelled())return;
   status.textContent='Listening to '+(i+1)+' of '+Math.min(24,files.length)+' · '+found+' found';
   const id=JSON.stringify([file.name,file.size,file.lastModified]);
   const existing=saved.memos.find(x=>x.id===id);
   if(existing&&clips.has(id)){duplicate++;first=first||existing;continue}
   try{
    if(!file.size||file.size>12000000)throw Error('size');
    const duration=await metadata(file);
    if(!Number.isFinite(duration)||duration>180||duration<1)throw Error('length');
    if(cancelled())return;
    const decoder=new OfflineAudioContext(1,1,8000);
    const data=await decoder.decodeAudioData(await file.arrayBuffer());
    if(data.duration>181)throw Error('length');
    const pcm=data.getChannelData(0);
    const fragment=existing||await detect(pcm,data.sampleRate,cancelled);
    if(cancelled())return;
    if(!fragment)continue;
    const item=existing||{...fragment,file:file.name,id,game:Math.floor(Math.random()*games.length)};
    const start=Math.floor(item.offset*data.sampleRate),finish=start+Math.ceil(endOf(item)*data.sampleRate);
    const snippet=pcm.slice(start,finish);
    const clip=decoder.createBuffer(1,snippet.length,data.sampleRate);
    clip.copyToChannel(snippet,0);clips.set(id,clip);
    first=first||item;
    if(!existing){saved.memos.push(item);found++;persist();counts()}else duplicate++;
   }catch(_){skips++}
  }
  if(cancelled())return;
  busy(false);
  if(first){air=first;lane='memos';show();bank.hidden=true;room.scrollTop=0}
  const over=Math.max(0,files.length-24),unclear=files.length-over-found-duplicate-skips;
  status.textContent=[found+' new '+(found===1?'sketch':'sketches'),duplicate?duplicate+' already here':'',
   unclear?unclear+' without a clear tune':'',skips?skips+' unreadable or outside limits':'',over?over+' beyond the first 24':''].filter(Boolean).join(' · ');
 };
 function metadata(file){
  return new Promise(resolve=>{
   const a=document.createElement('audio'),url=URL.createObjectURL(file);
   const finish=value=>{
    clearTimeout(wait);a.onloadedmetadata=a.onerror=null;
    a.removeAttribute('src');URL.revokeObjectURL(url);resolve(value);
   };
   const wait=setTimeout(()=>finish(NaN),8000);
   a.preload='metadata';a.onloadedmetadata=()=>finish(a.duration);a.onerror=()=>finish(NaN);a.src=url;
  });
 }
 const hide=()=>{if(document.hidden)stop()};
 document.addEventListener('visibilitychange',hide);
 currentStop=stop;
 unmount=()=>{
  gone=true;batch++;stop();clips.clear();
  document.removeEventListener('visibilitychange',hide);
  if(ac)ac.close().catch(()=>{});
  delete room.dataset.airs;el.remove();unmount=currentStop=()=>{};
 };
 show();
}
window.TLPAirs={mount,close:()=>unmount(),stop:()=>currentStop()};
})();
