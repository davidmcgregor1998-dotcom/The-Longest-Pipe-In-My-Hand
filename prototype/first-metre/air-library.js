/* Private archive reader. Only the currently selected original is read into memory.
   Pitch marks come directly from the supplied survey. They never gate the shuffle. */
(function(){
'use strict';
const KEY='tlp.lostAirs.favourites.1';
const time=s=>Math.floor(s/60)+':'+String(Math.floor(s%60)).padStart(2,'0');
const year=r=>r.date.slice(0,4);
const name=r=>r.title.replace(/\.m4a$/i,'');
const date=r=>new Date(r.date).toLocaleDateString('en-GB',{day:'numeric',month:'short',year:'numeric',timeZone:'UTC'});
const pitch=m=>['C','C♯','D','D♯','E','F','F♯','G','G♯','A','A♯','B'][m%12]+(Math.floor(m/12)-1);
function draw(pool,previous){
 if(pool.length<2)return pool[0];
 const other=pool.filter(r=>r.id!==previous);
 return other[Math.floor(Math.random()*other.length)];
}
function match(rows,q,period,filter,stars){
 const words=q.trim().toLowerCase().split(/\s+/);
 return rows.filter(r=>(!period||year(r)===period)&&
  (!filter||filter==='stars'&&stars.has(r.id)||filter==='midi'&&r.midi.length||filter===r.label)&&
  words.every(w=>(r.title+' '+r.date+' '+r.number).toLowerCase().includes(w)));
}
if(typeof module!=='undefined'&&module.exports){module.exports={draw,match};return}
let close=()=>{},stop=()=>{},update=()=>{};
function mount(body,dispatch){
 close();
 const room=body.closest('#room'),el=document.createElement('section');
 el.dataset.fog='off';el.className='air-library';room.dataset.airs='on';
 el.innerHTML=`
 <nav><button data-b="browse">Recordings</button><button data-b="stars">☆ Favourites</button><button data-b="games">Games</button></nav>
 <div data-b="empty" hidden>
  <div class="archive-label">FROM THE TAPE CUPBOARD</div>
  <h2>Bring your recordings home</h2>
  <p>Choose both Lost Airs ZIPs together, or add them one at a time. Leave them zipped. Your originals and pitch sketches will be copied into the Pipe for offline listening.</p>
  <p>Allow about 650 MB of free space. Keep the Pipe open until both packs are verified.</p>
 </div>
 <div data-b="desk" hidden>
  <div class="archive-label"><span data-b="count"></span><span data-b="date"></span></div>
  <h2 data-b="title"></h2>
  <div class="bank-controls"><button data-b="summon">↻ Summon</button><button data-b="star">☆ Favourite</button></div>
  <div class="tape">
   <audio preload="metadata" controls></audio>
   <div><button data-b="start">From start</button><button data-b="window"></button></div>
  </div>
  <div class="archive-label"><span data-b="label"></span><span data-b="score"></span></div>
  <div class="contour"></div>
  <p class="tiny" data-b="notes"></p>
  <div data-b="midi"></div>
  <details><summary>Pitch analysis &amp; date</summary><div data-b="info"></div></details>
 </div>
 <div data-b="browseList" hidden>
  <div class="filters"><input type="search" placeholder="Title, date or number" aria-label="Find a recording">
   <select aria-label="Year"><option value="">All years</option></select>
   <select aria-label="Filter"><option value="">All recordings</option><option value="stars">Favourites</option><option value="midi">With MIDI</option></select>
  </div>
  <div class="archive-label"><span data-b="hits"></span><button data-b="shuffle">Summon here ↻</button></div>
  <div data-b="rows"></div><div class="pages"><button data-b="prev">← Previous</button><button data-b="next">Next →</button></div>
 </div>
 <p class="status" role="status"></p>
 <footer><button data-b="packs">Add archive ZIPs</button><button data-b="review">Import favourites</button></footer>
 <input data-b="decisions" type="file" accept="application/json" hidden>`;
 body.append(el);
 const $=s=>el.querySelector('[data-b="'+s+'"]'),player=el.querySelector('audio'),message=el.querySelector('.status');
 const query=el.querySelector('[type=search]'),[period,filter]=el.querySelectorAll('select');
 const stars=new Set();
 try{
  for(const id of JSON.parse(localStorage.getItem(KEY)||'[]'))stars.add(id);
  const previous=JSON.parse(localStorage.getItem('preost-lost-airs-hunt-v1')||'{}');
  if(localStorage.getItem(KEY)===null)for(const [id,v] of Object.entries(previous))if(v==='keep')stars.add(id);
 }catch(_){}
 let all=[],rows=[],current=null,parts='',page=0,disposed=false,trackURL='',pending,revision=0;
 const request=async(path,signal)=>{
  const response=await fetch('/airs/'+path,{cache:'no-store',signal});
  if(!response.ok)throw Error('Unavailable');
  return response;
 };
 const speak=text=>{message.textContent=text};
 function pause(){player.pause()}
 function unload(){
  revision++;pending?.abort();player.pause();player.removeAttribute('src');player.load();
  if(trackURL)URL.revokeObjectURL(trackURL);trackURL='';
 }
 function save(){
  try{localStorage.setItem(KEY,JSON.stringify([...stars]))}
  catch(_){speak('Storage full. Favourites will last for this session only.')}
 }
 function marks(){
  const starred=current&&stars.has(current.id);
  $('star').textContent=starred?'★ Favourite':'☆ Favourite';
  $('star').setAttribute('aria-pressed',String(!!starred));
  $('stars').textContent='★ '+rows.filter(r=>stars.has(r.id)).length+' favourites';
 }
 function contour(r){
  const node=el.querySelector('.contour'),events=r.best.events;
  node.replaceChildren();
  $('notes').textContent=events.length?events.map(n=>pitch(n.note)).join('  ·  '):'No stable notes in this window. The original is intact.';
  if(!events.length)return;
  const ns='http://www.w3.org/2000/svg';
  function add(tag,atts){
   const shape=document.createElementNS(ns,tag);for(const [k,v] of Object.entries(atts))shape.setAttribute(k,v);return shape;
  }
  const svg=add('svg',{viewBox:'0 0 320 94',role:'img','aria-label':'Detected pitch over time'});
  const lo=Math.min(...events.map(e=>e.note)),hi=Math.max(lo+6,...events.map(e=>e.note));
  for(let j=0;j<5;j++)svg.append(add('path',{d:'M4 '+(14+16*j)+'h312',stroke:'#958670',opacity:'.46'}));
  const unit=306/Math.max(.01,r.best.seconds);
  for(const e of events){
   const x=7+unit*e.start,y=78-64*(e.note-lo)/(hi-lo);
   svg.append(add('path',{d:'M'+x+' '+y+'h'+Math.max(1,(e.end-e.start)*unit-1),'stroke-width':4,'stroke-linecap':'round',stroke:'#164465'}));
  }
  const cursor=add('path',{d:'M0 4v85',stroke:'#a43d14','stroke-width':1.6});
  function follow(){
   const t=player.currentTime-r.best.start;
   cursor.setAttribute('visibility',t>=0&&t<=r.best.seconds?'visible':'hidden');
   cursor.setAttribute('transform','translate('+(7+t*unit)+' 0)');
  }
  player.ontimeupdate=follow;follow();svg.append(cursor);node.append(svg);
  svg.onclick=e=>{
   const box=svg.getBoundingClientRect(),f=((e.clientX-box.left)/box.width*320-7)/306;
   playAt(r.best.start+Math.max(0,Math.min(1,f))*r.best.seconds);
  };
 }
 function playAt(seconds){
  if(!trackURL)return;
  player.currentTime=Math.max(0,Math.min(seconds,current.duration));
  player.play().catch(()=>{if(!disposed)speak('Press play on the recording to listen.')});
 }
 function detail(r){
  const info=$('info');info.replaceChildren();
  function line(s){const p=document.createElement('p');p.textContent=s;info.append(p)}
  line(new Date(r.date).toLocaleString('en-GB',{timeZone:'Europe/London',timeZoneName:'short'})+' · '+r.duration.toFixed(2)+' seconds');
  line(r.screened_seconds.toFixed(1)+' seconds analysed. A steady pitch can also be speech.');
  for(const w of r.windows)line(time(w.start)+' · '+w.note_count+' notes · '+w.distinct+' pitches · '+Math.round(w.voiced*100)+'% voiced · '+Math.round(w.stable*100)+'% stable');
  if(r.pilot)line('First pass · '+r.pilot.notes+' notes over '+r.pilot.analyzed_seconds.toFixed(1)+' seconds');
  line('No. '+r.number+' · '+r.title);
 }
 async function show(r){
  if(!r)return;
  unload();const token=revision;current=r;
  $('desk').hidden=false;$('browseList').hidden=true;$('empty').hidden=true;
  $('count').textContent='TAPE '+String(r.number).padStart(3,'0')+' / '+all.length;
  $('date').textContent=date(r);$('title').textContent=name(r);marks();
  $('window').textContent='Pitch window · '+time(r.best.start);
  $('start').disabled=$('window').disabled=true;
  $('label').textContent=r.label;$('score').textContent=r.best.note_count+' notes';
  el.querySelector('details').open=false;player.ontimeupdate=null;
  contour(r);detail(r);$('midi').replaceChildren();
  for(const item of r.midi){
   const b=document.createElement('button');b.textContent='Save MIDI · '+(item.kind==='pilot'?'first pass':'pitch window')+' ↓';
   b.onclick=()=>{pause();dispatch('exportAirMidi',{file:item.path,title:(name(r).slice(0,64)+' '+year(r)+' '+item.kind)})};
   $('midi').append(b);
  }
  room.scrollTop=0;pending=new AbortController();
  try{
   const response=await request(r.sha256+'.m4a',pending.signal),bytes=await response.blob();
   if(disposed||token!==revision)return;
   trackURL=URL.createObjectURL(bytes);player.src=trackURL;
   $('start').disabled=$('window').disabled=false;
  }catch(_){if(!disposed&&token===revision)speak('Could not load this recording. Try another tape.')}
 }
 function browse(starsOnly=false){
  pause();$('desk').hidden=true;$('browseList').hidden=false;
  query.value='';period.value='';filter.value=starsOnly?'stars':'';render();room.scrollTop=0;
 }
 function results(){return match(rows,query.value,period.value,filter.value,stars)}
 function render(at=0){
  const list=results(),box=$('rows');box.replaceChildren();page=at;
  $('hits').textContent=list.length+' / '+rows.length+' recordings';
  $('shuffle').disabled=!list.length;
  if(!list.length)box.textContent=filter.value==='stars'?'Star a tape to keep it here.':'No recordings match these filters.';
  for(const r of list.slice(page,page+35)){
   const b=document.createElement('button'),label=document.createElement('span'),stamp=document.createElement('small');
   label.textContent=(stars.has(r.id)?'★ ':'')+name(r);
   stamp.textContent=date(r)+' · '+time(r.duration)+(r.midi.length?' · MIDI':'')+' · No. '+r.number;
   b.append(label,stamp);b.onclick=()=>show(r);box.append(b);
  }
  $('prev').disabled=!page;$('next').disabled=page+35>=list.length;
 }
 function fillFilters(){
  period.options.length=1;filter.options.length=3;
  for(const y of new Set(rows.map(year)))period.add(new Option(y,y));
  for(const type of new Set(rows.map(r=>r.label)))filter.add(new Option(type,type));
 }
 async function status(s){
  if(disposed)return;
  speak(s.message||'');$('packs').disabled=s.busy;
  $('packs').textContent=s.busy?'Importing…':s.parts.length===1?'Add second ZIP':s.parts.length?'Both ZIPs installed':'Add archive ZIPs';
  $('packs').hidden=s.parts.length===2&&!s.busy;
  $('empty').hidden=!!s.parts.length;
  $('review').hidden=$('browse').disabled=$('stars').disabled=!s.parts.length;
  if(!s.parts.length||parts===s.parts.join())return;
  parts=s.parts.join();
  try{
   if(!all.length)all=(await (await request('catalogue.json')).json()).entries;
   if(disposed||parts!==s.parts.join())return;
   rows=all.filter(x=>s.parts.includes(x.part));
   fillFilters();marks();
   if(!current)show(draw(rows));
   else if(!$('browseList').hidden)render();
  }catch(_){parts='';speak('The catalogue could not be opened. Reopen the music paper.')}
 }
 $('packs').onclick=()=>{pause();if(!dispatch('importAirs',{}))speak('Choose your packs inside the Android launcher.')};
 $('star').onclick=()=>{if(!current)return;if(stars.has(current.id))stars.delete(current.id);else stars.add(current.id);save();marks()};
 $('start').onclick=()=>playAt(0);$('window').onclick=()=>playAt(current.best.start);
 $('summon').onclick=()=>show(draw(rows,current?.id));
 $('shuffle').onclick=()=>show(draw(results(),current?.id));
 $('browse').onclick=()=>browse();$('stars').onclick=()=>browse(true);
 $('prev').onclick=()=>{render(Math.max(0,page-35));room.scrollTop=0};
 $('next').onclick=()=>{render(page+35);room.scrollTop=0};
 for(const e of [query,period,filter])e.oninput=()=>render();
 $('review').onclick=()=>{pause();$('decisions').click()};
 $('decisions').onchange=async e=>{
  const f=e.target.files[0];e.target.value='';if(!f)return;
  try{
   if(f.size>1000000)throw Error();
   const r=JSON.parse(await f.text());
   if(r.schema!=='lost-airs-review-v1'||!r.decisions)throw Error();
   let n=0;
   for(const x of all)if(r.decisions[x.id]==='keep'){stars.add(x.id);n++}
   speak(n+' keeps matched.');save();marks();if(!$('browseList').hidden)render();
  }catch(_){speak('Choose a Lost Airs review decisions JSON file.')}
 };
 $('games').onclick=()=>{
  close();window.TLPAirs.mount(body);
  if(!window.TLPNative&&!window.__airTest)return;
  const link=document.createElement('button');link.textContent='← Recordings';link.className='air-return';
  link.onclick=()=>{window.TLPAirs.close();link.remove();mount(body,dispatch)};body.prepend(link);
  close=()=>{link.remove();close=()=>{}};
 };
 const hide=()=>{if(document.hidden)pause()};
 document.addEventListener('visibilitychange',hide);
 close=()=>{
  disposed=true;unload();document.removeEventListener('visibilitychange',hide);
  el.remove();delete room.dataset.airs;close=stop=update=()=>{};
 };
 stop=pause;update=status;
 if(window.TLPNative||window.__airTest){
  $('desk').hidden=true;$('browse').disabled=$('stars').disabled=true;
  request('status.json').then(r=>r.json()).then(status).catch(()=>{if(!disposed)status({parts:[],message:'Archive unavailable. Reopen the sheet to retry.'})});
 }else $('games').click();
}
window.TLPAirLibrary={mount,close:()=>close(),stop:()=>stop(),status:s=>update(s)};
})();
