/* Listening as a pub (iBeer, 15 Dec): four hand pumps on the bar wear the real app icons as pump
   clips. Pull one: the handle comes towards you, a pint pours, and that app opens. The pint stays,
   sloshing with tilt (beer stays level with the world), foam on top, bubbles rising. Decoration
   around a plain choice; nothing here is required to open the app (a second tap opens at once). */
(function(){
'use strict';
const css=`#room:has(.pub){overflow:hidden;background:#140a05}
#room:has(.pub) #back,#room:has(.pub) #roomTitle{position:relative;z-index:3;color:#f1dfbd!important;text-shadow:0 1px 0 #000}
#room:has(.pub) #back{background:none!important;border:0!important;box-shadow:none!important;font:400 26px/1 Georgia,serif;min-width:48px;min-height:44px}
.pub .pump,.pub .pump:hover,.pub .pump:active{background:none!important;border:0!important;box-shadow:none!important;outline:none;min-height:0;color:inherit}
#room:has(.pub) #roomTitle{font:600 15px/1 Georgia,serif;letter-spacing:.32em;text-transform:uppercase;text-align:center;margin:6px 0 0}
.pub{position:absolute;inset:0;z-index:1}
.pub canvas{position:absolute;inset:0;width:100%;height:100%;display:block}
.pub-pumps{position:absolute;left:0;right:0;top:15%;height:42%;display:flex;justify-content:space-evenly;align-items:flex-end;z-index:2}
.pump{position:relative;width:22%;height:100%;background:none;border:0;padding:0;display:flex;flex-direction:column;align-items:center;justify-content:flex-end;cursor:pointer;-webkit-tap-highlight-color:transparent}
.pump-arm{position:relative;display:flex;flex-direction:column;align-items:center;transform-origin:50% 100%;transition:transform .32s cubic-bezier(.3,1.4,.5,1)}
.pump.pull .pump-arm{transform:perspective(260px) rotateX(-38deg) translateY(4px)}
.pump-clip{width:58px;height:58px;border-radius:13px;background:#222 center/cover no-repeat;border:3px solid #c9a456;box-shadow:0 3px 8px #000a,inset 0 0 0 1px #0008;display:grid;place-items:center;font:700 15px/1 Georgia,serif;color:#fff;overflow:hidden}
.pump-clip img{width:100%;height:100%;object-fit:cover;display:block}
.pump-handle{width:15px;height:min(13vh,92px);margin-top:-2px;border-radius:7px 7px 3px 3px;background:linear-gradient(90deg,#050302,#3a2414 38%,#140a05 62%,#000)}
.pump-ferrule{width:24px;height:12px;border-radius:3px;background:linear-gradient(90deg,#6b4c1a,#f2d58a 40%,#a5792c 70%,#4a3311)}
.pump-name{margin-top:7px;font:600 11px/1 Georgia,serif;letter-spacing:.06em;color:#e9d3a6;text-shadow:0 1px 0 #000;white-space:nowrap}
.pub-status{position:absolute;left:12px;right:12px;bottom:10px;z-index:3;font:13px Georgia,serif;color:#e9d3a6;text-align:center}`;
const FALLBACK={spotify:['#1ed760','≋'],bandcamp:['#1da0c3','bc'],nts:['#111','NTS'],soundcloud:['#ff5500','☁']};
let icons={},styled=false,tiltG=0;
/* tapered pint in unit coordinates: bottom narrower than the rim */
const GLASS=[[-.39,1],[.39,1],[.5,0],[-.5,0]];
function clipBelow(poly,angle,offset){ // part of poly below the line through (0,offset) tilted by angle (y down)
 const nx=Math.sin(angle),ny=Math.cos(angle),d=offset*ny;const out=[];
 for(let i=0;i<poly.length;i++){const a=poly[i],b=poly[(i+1)%poly.length];
  const da=a[0]*nx+a[1]*ny-d,db=b[0]*nx+b[1]*ny-d;
  if(da>=0)out.push(a);
  if((da>=0)!==(db>=0)){const t=da/(da-db);out.push([a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t])}}
 return out}
function area(p){let s=0;for(let i=0;i<p.length;i++){const a=p[i],b=p[(i+1)%p.length];s+=a[0]*b[1]-b[0]*a[1]}return Math.abs(s)/2}
const FULL=area(GLASS);
function level(volume,angle){ // surface offset giving that fraction of the glass
 let lo=-.6,hi=1.6;for(let k=0;k<26;k++){const m=(lo+hi)/2;if(area(clipBelow(GLASS,angle,m))/FULL>volume)lo=m;else hi=m}return(lo+hi)/2}
function mount(body,services,dispatch,status){
 if(!styled){const s=document.createElement('style');s.textContent=css;document.head.append(s);styled=true}
 const pub=document.createElement('div');pub.className='pub';pub.dataset.fog='off';
 const cv=document.createElement('canvas');pub.append(cv);
 const pumps=document.createElement('div');pumps.className='pub-pumps';pub.append(pumps);
 const note=document.createElement('div');note.className='pub-status';note.setAttribute('aria-live','polite');pub.append(note);
 let V=.0,F=0,ang=0,vel=0,pour=0,pourUntil=0,pendingOpen=null,last=0;
 const bubbles=[];
 for(const [id,name] of services){
  const b=document.createElement('button');b.type='button';b.className='pump';b.dataset.kind=id;b.setAttribute('aria-label','Open '+name);
  const arm=document.createElement('span');arm.className='pump-arm';
  const clip=document.createElement('span');clip.className='pump-clip';
  if(icons[id]){const im=new Image();im.alt='';im.src=icons[id];clip.append(im)}else{const [bg,m]=FALLBACK[id]||['#333','·'];clip.style.background=bg;clip.textContent=m}
  arm.append(clip,Object.assign(document.createElement('span'),{className:'pump-handle'}),Object.assign(document.createElement('span'),{className:'pump-ferrule'}));
  b.append(arm,Object.assign(document.createElement('span'),{className:'pump-name',textContent:name}));
  b.onclick=()=>{
   if(pendingOpen&&pendingOpen.id===id){go(id,name);return}      // second tap: straight there
   b.classList.add('pull');setTimeout(()=>b.classList.remove('pull'),900);
   pour=1;pourUntil=performance.now()+1150;pendingOpen={id,name,at:performance.now()+1350};
  };
  pumps.append(b);
 }
 function go(id,name){pendingOpen=null;
  if(window.TLPCapabilities?.musicServices?.includes(id)&&dispatch('openMusicService',{service:id}))return;
  note.textContent=name+' opens on the phone.'}
 body.append(pub);
 const ctx=cv.getContext('2d');
 const rnd=(s=>()=>(s=(s*16807)%2147483647)/2147483647)(42);
 const lights=Array.from({length:26},()=>({x:rnd(),y:.05+rnd()*.3,r:6+rnd()*16,h:rnd()<.7?[255,190,110]:[255,236,200],a:.25+rnd()*.4}));
 function frame(t){
  if(!pub.isConnected)return;
  const dt=Math.min(.05,(t-(last||t))/1000);last=t;
  const w=pub.clientWidth,h=pub.clientHeight,k=Math.min(2,devicePixelRatio||1);
  if(cv.width!==Math.round(w*k)||cv.height!==Math.round(h*k)){cv.width=Math.round(w*k);cv.height=Math.round(h*k)}
  ctx.setTransform(k,0,0,k,0,0);
  // back bar: warm dark wood, a mirror strip full of out-of-focus lights
  let g=ctx.createLinearGradient(0,0,0,h);g.addColorStop(0,'#2b170b');g.addColorStop(.55,'#1a0d06');g.addColorStop(1,'#0c0603');
  ctx.fillStyle=g;ctx.fillRect(0,0,w,h);
  ctx.fillStyle='#0a0503';ctx.fillRect(0,h*.06,w,h*.34);
  for(const L of lights){const x=L.x*w,y=L.y*h,a=L.a*(.85+.15*Math.sin(t/900+L.x*20));
   const rg=ctx.createRadialGradient(x,y,0,x,y,L.r);rg.addColorStop(0,`rgba(${L.h},${a})`);rg.addColorStop(.75,`rgba(${L.h},${a*.55})`);rg.addColorStop(1,`rgba(${L.h},0)`);
   ctx.fillStyle=rg;ctx.beginPath();ctx.arc(x,y,L.r,0,7);ctx.fill()}
  ctx.strokeStyle='rgba(0,0,0,.35)';for(let x=0;x<w;x+=w/7){ctx.beginPath();ctx.moveTo(x,h*.4);ctx.lineTo(x,h*.57);ctx.stroke()}
  // bar counter
  const top=h*.57;g=ctx.createLinearGradient(0,top,0,top+h*.06);g.addColorStop(0,'#c58a4a');g.addColorStop(.25,'#7a4b22');g.addColorStop(1,'#3a210e');
  ctx.fillStyle=g;ctx.fillRect(0,top,w,h*.06);
  g=ctx.createLinearGradient(0,top+h*.06,0,h);g.addColorStop(0,'#2a1709');g.addColorStop(1,'#120904');ctx.fillStyle=g;ctx.fillRect(0,top+h*.06,w,h);
  ctx.fillStyle='rgba(242,213,138,.75)';ctx.fillRect(0,h*.79,w,2);ctx.fillStyle='rgba(0,0,0,.5)';ctx.fillRect(0,h*.79+2,w,2);
  // beer physics: surface follows gravity with a little slosh; strong tilts spill
  const target=Math.max(-.75,Math.min(.75,-tiltG));
  vel+=((target-ang)*38-vel*4.2)*dt;ang+=vel*dt;
  if(pour>0){V=Math.min(.86,V+dt*.75);F=Math.min(.12,F+dt*.16);if(t>pourUntil)pour=0}
  else F=V>.05?Math.max(.045,F-dt*.012):Math.max(0,F-dt*.05);   // a head only on beer
  if(Math.abs(ang)>.8&&V>0)V=Math.max(0,V-dt*.1*(Math.abs(ang)-.8)*6);   // tipped well over: it goes over the rim
  if(pendingOpen&&t>pendingOpen.at)go(pendingOpen.id,pendingOpen.name);
  // the pint, in front of the bar
  const gw=Math.min(w*.36,130),gh=gw*1.55,gx=w/2,gy=h-gh-h*.04;
  const P=p=>[gx+p[0]*gw,gy+p[1]*gh];
  ctx.save();ctx.beginPath();GLASS.map(P).forEach((p,i)=>i?ctx.lineTo(...p):ctx.moveTo(...p));ctx.closePath();ctx.clip();
  ctx.fillStyle='rgba(255,240,220,.06)';ctx.fillRect(gx-gw,gy,gw*2,gh);
  const wob=Math.sin(t/180)*vel*.03;
  if(V+F>.002){
   const sf=level(Math.min(.995,V+F),ang+wob);const fpoly=clipBelow(GLASS,ang+wob,sf).map(P);
   ctx.fillStyle='#f7efdc';ctx.beginPath();fpoly.forEach((p,i)=>i?ctx.lineTo(...p):ctx.moveTo(...p));ctx.closePath();ctx.fill();
   if(V>.002){
    const sl=level(V,ang+wob),lpoly=clipBelow(GLASS,ang+wob,sl).map(P);
    g=ctx.createLinearGradient(0,gy,0,gy+gh);g.addColorStop(0,'#f2b33d');g.addColorStop(1,'#a8560f');
    ctx.fillStyle=g;ctx.beginPath();lpoly.forEach((p,i)=>i?ctx.lineTo(...p):ctx.moveTo(...p));ctx.closePath();ctx.fill();
    // bubbles rise straight up through the beer
    if(bubbles.length<40&&Math.random()<.6)bubbles.push({x:(Math.random()-.5)*.7,y:.98,v:.12+Math.random()*.2,r:.6+Math.random()*1.3});
    ctx.fillStyle='rgba(255,236,190,.7)';
    for(let i=bubbles.length-1;i>=0;i--){const b=bubbles[i];b.y-=b.v*dt;const surf=sl+Math.tan(ang)*b.x;
     if(b.y<surf){bubbles.splice(i,1);continue}ctx.beginPath();ctx.arc(gx+b.x*gw,gy+b.y*gh,b.r,0,7);ctx.fill()}
   }
  }
  if(pour>0){ctx.fillStyle='rgba(240,170,60,.9)';ctx.fillRect(gx-2.5,gy-10,5,gh*(1-Math.min(.86,V))+10)}
  ctx.restore();
  // glass: rim, sides and a long highlight
  ctx.strokeStyle='rgba(255,250,240,.55)';ctx.lineWidth=1.6;ctx.beginPath();GLASS.map(P).forEach((p,i)=>i?ctx.lineTo(...p):ctx.moveTo(...p));ctx.closePath();ctx.stroke();
  ctx.fillStyle='rgba(255,255,255,.18)';ctx.beginPath();ctx.moveTo(...P([-.4,.06]));ctx.lineTo(...P([-.32,.06]));ctx.lineTo(...P([-.27,.92]));ctx.lineTo(...P([-.31,.92]));ctx.fill();
  if(V<.01&&!pour){ctx.fillStyle='rgba(233,211,166,.75)';ctx.font='13px Georgia,serif';ctx.textAlign='center';ctx.fillText('pull a pump',gx,gy+gh*.55)}
  requestAnimationFrame(frame);
 }
 requestAnimationFrame(frame);
 return true;
}
window.TLPPub={mount,
 icons:map=>{if(map&&typeof map==='object')for(const [k,v] of Object.entries(map))if(typeof v==='string'&&v.startsWith('data:image/png;base64,'))icons[k]=v;return true},
 tilt:(beta,gamma)=>{if(Number.isFinite(gamma))tiltG=gamma*Math.PI/180}};
})();
