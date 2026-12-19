/* Listening as a pint (after iBeer, Hottrix 2008; drawn fresh). A lazy Susan of drinks behind the
   frosted window, each in its own glass with the app's logo printed on it:
     Spotify    – cloudy German wheat beer (Erdinger-ish) in a tall weizen vase, huge head
     Bandcamp   – hipster IPA in a stemmed teku glass
     NTS        – stout in a tulip pint
     SoundCloud – hazy orange IPA in a nonic pint
     (and a glass of water, which opens nothing)
   Drag left/right to swivel the tray; it settles on the nearest glass. The front drink stays level
   with the world (the phone's own gravity, smoothed); tip it like a pint and it runs over the lip,
   faster the further you tip: you're drinking it. Empty glass = that app opens. Tap an empty glass
   for a fresh pour, shake for more head, double-tap (or "open now") to skip the drinking. */
(function(){
'use strict';
const css=`#room:has(.pub){overflow:hidden;background:transparent!important}
#room:has(.pub) #roomTitle{display:none!important}
#room:has(.pub) #back{position:relative;z-index:3;background:none!important;border:0!important;box-shadow:none!important;color:rgba(255,255,255,.82)!important;font:500 34px/1 TLPHand,cursive;min-width:48px;min-height:44px;text-shadow:0 1px 3px rgba(0,0,0,.35)}
body:has(#room:not([hidden]) .pub) #pipe{opacity:0!important;transition:opacity .3s}
.pub{position:absolute;inset:0;z-index:1;touch-action:none;-webkit-backdrop-filter:blur(7px) saturate(.85);backdrop-filter:blur(7px) saturate(.85)}
.pub canvas{position:absolute;inset:0;width:100%;height:100%;display:block}
.pub-foot{position:absolute;left:0;right:0;bottom:6px;z-index:2;display:flex;justify-content:space-between;align-items:center;padding:0 16px;font:500 19px/1 TLPHand,cursive;color:rgba(255,255,255,.7);text-shadow:0 1px 3px rgba(0,0,0,.3)}
.pub-foot button{background:none!important;border:0!important;box-shadow:none!important;color:rgba(255,255,255,.88);font:700 21px/1 TLPHand,cursive;padding:10px 2px;min-height:42px}
.pub-status{position:absolute;left:0;right:0;top:40%;text-align:center;z-index:2;font:700 30px/1.2 TLPHand,cursive;color:rgba(255,255,255,.9);text-shadow:0 1px 4px rgba(0,0,0,.4);pointer-events:none}`;
const FALLBACK={spotify:['#1ed760','≋'],bandcamp:['#1da0c3','bc'],nts:['#111','N'],soundcloud:['#ff5500','☁']};

/* Glass profiles: right-hand side, rim to bottom, in glass heights; x is the half-width.
   inner = where the drink can be (rim edge first); solid base below it, or a stem and foot. */
function glass(profile,opt={}){
 const R=profile.map(([x,y])=>[x,y]),L=R.slice().reverse().map(([x,y])=>[-x,y]),last=R[R.length-1];
 const inner=[[-R[0][0],R[0][1]],...R,...L.slice(0,-1)];
 const out=opt.stem?inner:[[-R[0][0],0],...R,[last[0]*.985,1],[-last[0]*.985,1],...L.slice(0,-1)];
 return{inner,out,right:opt.stem?R:[...R,[last[0]*.985,1]],bottom:last[1],stem:opt.stem||null,foot:opt.foot||0};
}
const GLASSES={
 nonic:glass([[.282,0],[.3,.1],[.291,.17],[.243,.93]]),
 weizen:glass([[.16,0],[.172,.12],[.162,.3],[.128,.55],[.104,.78],[.102,.93]]),
 tulip:glass([[.205,0],[.218,.1],[.208,.28],[.172,.55],[.146,.93]]),
 teku:glass([[.19,0],[.17,.08],[.17,.16],[.2,.32],[.15,.48],[.05,.57],[.018,.585]],{stem:[.585,.95,.016],foot:.17}),
 tumbler:glass([[.21,0],[.18,.88]]),
};
// colours (top, deep, head), haze, glass, head share, drink share
const DRINK={
 spotify:{c:['#f6c75a','#d98f1f','#fffaf0'],haze:.24,glass:'weizen',head:.24,vol:.58},
 bandcamp:{c:['#f0a64a','#a5520f','#f8eed8'],haze:.1,glass:'teku',head:.06,vol:.78},
 nts:{c:['#3b200f','#0b0503','#e9d6b0'],haze:0,glass:'tulip',head:.07,vol:.8},
 soundcloud:{c:['#f7ae4e','#c4621a','#fcf3e2'],haze:.16,glass:'nonic',head:.07,vol:.8},
 water:{c:['rgba(215,235,250,.28)','rgba(170,205,230,.34)','#ffffff'],haze:0,glass:'tumbler',head:0,vol:.8,water:true},
};
let icons={},styled=false,tiltA=null,motionSeen=false;
const iconImg={};
const dot=(p,n)=>p[0]*n[0]+p[1]*n[1];
function below(poly,n,d){const out=[];
 for(let i=0;i<poly.length;i++){const a=poly[i],b=poly[(i+1)%poly.length],da=dot(a,n)-d,db=dot(b,n)-d;
  if(da>=0)out.push(a);
  if((da>=0)!==(db>=0)){const t=da/(da-db);out.push([a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t])}}
 return out}
function area(p){let s=0;for(let i=0;i<p.length;i++){const a=p[i],b=p[(i+1)%p.length];s+=a[0]*b[1]-b[0]*a[1]}return Math.abs(s)/2}
for(const g of Object.values(GLASSES))g.full=area(g.inner);
const gdir=a=>[Math.sin(a),Math.cos(a)];
function surface(G,vol,a){const n=gdir(a);let lo=Infinity,hi=-Infinity;for(const p of G.inner){const q=dot(p,n);lo=Math.min(lo,q);hi=Math.max(hi,q)}
 if(vol<=0)return hi;if(vol>=1)return lo;
 for(let k=0;k<28;k++){const m=(lo+hi)/2;if(area(below(G.inner,n,m))/G.full>vol)lo=m;else hi=m}return(lo+hi)/2}
function capacity(G,a){const n=gdir(a),r=G.inner,lip=Math.max(dot(r[0],n),dot(r[1],n));return area(below(r,n,lip))/G.full}
function lowLip(G,a){const n=gdir(a),r=G.inner;return dot(r[0],n)>=dot(r[1],n)?r[0]:r[1]}
function halfWidth(G,y){const R=G.right;for(let i=0;i<R.length-1;i++){const a=R[i],b=R[i+1];if(y>=a[1]&&y<=b[1]){const t=(y-a[1])/((b[1]-a[1])||1);return a[0]+(b[0]-a[0])*t}}return R[R.length-1][0]}
/* the clipped drink with its straight surface replaced by a gentle wave */
function wavy(poly,n,d,amp,t){if(amp<.0006||poly.length<3)return poly;const out=[],tg=[n[1],-n[0]];
 for(let i=0;i<poly.length;i++){const a=poly[i],b=poly[(i+1)%poly.length];out.push(a);
  if(Math.abs(dot(a,n)-d)<1e-7&&Math.abs(dot(b,n)-d)<1e-7){
   for(let k=1;k<12;k++){const s=k/12,x=a[0]+(b[0]-a[0])*s,y=a[1]+(b[1]-a[1])*s,u=dot([x,y],tg),e=Math.sin(Math.PI*s);
    const off=amp*e*(Math.sin(u*38+t*7.1)+.5*Math.sin(u*71-t*11.3));out.push([x-n[0]*off,y-n[1]*off])}}}
 return out}
const rand=s=>()=>(s=(s*16807)%2147483647)/2147483647;
const r1=rand(11),FOAMB=Array.from({length:140},()=>[r1()-.5,r1(),.004+r1()*.012,.25+r1()*.5]);
const r2=rand(23),DROPS=Array.from({length:70},()=>({u:(r2()*2-1)*.92,y:.2+r2()*.72,r:.004+r2()*.009,a:.4+r2()*.5}));

function mount(body,services0,dispatch,status){
 if(!styled){const s=document.createElement('style');s.textContent=css;document.head.append(s);styled=true}
 const services=[...services0,['water','Water']];
 const N=services.length;
 const pub=document.createElement('div');pub.className='pub';pub.dataset.fog='off';
 const cv=document.createElement('canvas');pub.append(cv);
 const note=document.createElement('div');note.className='pub-status';note.setAttribute('aria-live','polite');pub.append(note);
 const foot=document.createElement('div');foot.className='pub-foot';
 const hint=document.createElement('span');
 const open=document.createElement('button');open.type='button';open.textContent='open now →';
 foot.append(hint,open);pub.append(foot);
 for(const [id] of services)if(icons[id]&&!iconImg[id]){const im=new Image();im.src=icons[id];iconImg[id]=im}

 let pos=0,target=0,cur=0,V=.8,F=.08,ang=0,vel=0,pourT=0,flow=0,done=false,emptying=false,needUpright=false,last=0,motion=false,shake=0,fdt=.016,time=0;
 const laces=[];let lastLace=-1;
 const bubbles=[],drops=[];
 const mod=i=>((i%N)+N)%N;
 const D=()=>DRINK[services[cur][0]]||DRINK.soundcloud;
 function fresh(pour){const d=D();V=pour?0:d.vol;F=pour?0:d.head;pourT=pour?1.3:0;done=false;emptying=false;laces.length=0;lastLace=-1;bubbles.length=0;note.textContent=''}
 function label(){const [id,name]=services[cur];open.style.visibility=id==='water'?'hidden':'visible';open.setAttribute('aria-label','Open '+name+' now');pub.setAttribute('aria-label',name+': drag to turn, tip to drink')}
 function go(){const [id,name]=services[cur];done=true;needUpright=true;
  if(id==='water'){listen();return}
  if(window.TLPCapabilities?.musicServices?.includes(id)&&dispatch('openMusicService',{service:id})){note.textContent='';setTimeout(()=>{if(pub.isConnected)fresh(true)},1600);return}
  note.textContent=name+' opens on the phone'}
 /* the glass of water: a minute of listening, written into the fog a line at a time
    (original prompts after Pauline Oliveros's Deep Listening; her own texts aren't reproduced) */
 const LISTEN=['put the phone down','listen for the furthest sound you can hear','now the nearest one: your breath counts',
  'find a sound that was there all along','let every sound be the same size','when one stops, listen to what is left','after Pauline Oliveros'];
 let listening=0,calm=0,calmTo=0; // calm: the glasses fade away while the listening text is up
 function listen(){const run=++listening;let i=0;calmTo=1;note.style.transition='opacity 1.6s';
  const step=()=>{if(run!==listening||!pub.isConnected)return;if(i>=LISTEN.length){note.style.opacity='0';setTimeout(()=>{if(run===listening){note.textContent='';note.style.opacity='1';calmTo=0;fresh(true)}},1800);return}
   note.style.opacity='0';setTimeout(()=>{if(run!==listening)return;note.textContent=LISTEN[i];note.style.opacity=i===LISTEN.length-1?'.6':'1';i++;setTimeout(step,i===LISTEN.length?4000:9000)},900)};
  step()}
 open.onclick=go;label();fresh(false);

 // drag = swivel the tray; tap an empty glass = pour; double tap = open now
 let down=null,lastTap=0,dragging=false,vx=0,lx=0,lt=0;
 pub.addEventListener('pointerdown',e=>{if(e.target.closest('button'))return;down={x:e.clientX,y:e.clientY,t:performance.now(),p:pos};dragging=false;vx=0;lx=e.clientX;lt=performance.now();try{pub.setPointerCapture(e.pointerId)}catch(_){}});
 pub.addEventListener('pointermove',e=>{if(!down)return;const dx=e.clientX-down.x;if(!dragging&&Math.abs(dx)>10)dragging=true;
  if(dragging){pos=down.p-dx/(pub.clientWidth*.55);const now=performance.now();vx=(e.clientX-lx)/Math.max(1,now-lt);lx=e.clientX;lt=now}});
 pub.addEventListener('pointerup',e=>{if(!down)return;const d=down;down=null;
  if(dragging){dragging=false;target=Math.round(pos-vx*.35);return}
  const now=performance.now();if(Math.abs(e.clientX-d.x)<12&&Math.abs(e.clientY-d.y)<12&&now-d.t<350){
   if(now-lastTap<330){lastTap=0;go();return}lastTap=now;
   setTimeout(()=>{if(lastTap===now&&V+F<.35&&pourT<=0)fresh(true)},340)}});
 pub.addEventListener('pointercancel',()=>{down=null;if(dragging){dragging=false;target=Math.round(pos)}});

 // real gravity from the phone, smoothed so hand jitter doesn't shake the beer
 let sgx=0,sgy=9.8;
 function onMotion(e){const g=e.accelerationIncludingGravity;if(!g||!Number.isFinite(g.x)||!Number.isFinite(g.y))return;
  if(!pub.isConnected){removeEventListener('devicemotion',onMotion);return}
  motion=true;motionSeen=true;sgx+=(g.x-sgx)*.22;sgy+=(g.y-sgy)*.22;
  if(Math.hypot(sgx,sgy)>2.5)tiltA=Math.atan2(-sgx,sgy);
  const z=Number.isFinite(g.z)?g.z:0;shake=Math.max(shake*.9,Math.abs(Math.hypot(g.x,g.y,z)-9.81))}
 addEventListener('devicemotion',onMotion);

 body.append(pub);
 const ctx=cv.getContext('2d');

 function drawGlass(o){
  const {cx,base,H,theta,alpha,id,front}=o,d=DRINK[id]||DRINK.soundcloud,G=GLASSES[d.glass],[c1,c2,head]=d.c;
  const vol=front?V:d.vol,foam=front?F:d.head,a=o.a,amp=front?Math.min(.018,Math.abs(vel)*.012+flow*.01):0;
  const P=p=>[cx+p[0]*H,base-H+p[1]*H];
  const path=poly=>{ctx.beginPath();poly.map(P).forEach((p,i)=>i?ctx.lineTo(...p):ctx.moveTo(...p));ctx.closePath()};
  const wr=G.right[0][0]*2,bw=G.right[G.right.length-1][0];
  ctx.save();ctx.globalAlpha=alpha;
  // shadow on the tray
  let g=ctx.createRadialGradient(cx,base,0,cx,base,H*.24);g.addColorStop(0,'rgba(0,0,0,.32)');g.addColorStop(1,'rgba(0,0,0,0)');
  ctx.save();ctx.translate(cx,base);ctx.scale(1,.16);ctx.translate(-cx,-base);ctx.fillStyle=g;ctx.beginPath();ctx.arc(cx,base,H*.24,0,7);ctx.fill();ctx.restore();
  // stem and foot (stemmed glasses)
  if(G.stem){const [y0,y1,sw]=G.stem;g=ctx.createLinearGradient(cx-sw*H,0,cx+sw*H,0);g.addColorStop(0,'rgba(255,255,255,.45)');g.addColorStop(.5,'rgba(255,255,255,.1)');g.addColorStop(1,'rgba(255,255,255,.35)');
   ctx.fillStyle=g;path([[-sw,y0],[sw,y0],[sw*1.1,y1],[-sw*1.1,y1]]);ctx.fill();
   ctx.save();ctx.translate(cx,base-H*.02);ctx.scale(1,.16);g=ctx.createRadialGradient(0,0,0,0,0,G.foot*H);g.addColorStop(0,'rgba(255,255,255,.16)');g.addColorStop(1,'rgba(255,255,255,.05)');
   ctx.fillStyle=g;ctx.beginPath();ctx.arc(0,0,G.foot*H,0,7);ctx.fill();ctx.strokeStyle='rgba(255,255,255,.5)';ctx.lineWidth=7;ctx.stroke();ctx.restore()}
  path(G.out);ctx.fillStyle='rgba(235,242,246,.07)';ctx.fill();
  // the drink
  const n=gdir(a),tg=[n[1],-n[0]];ctx.save();path(G.inner);ctx.clip();
  if(vol+foam>.002){
   const sf=surface(G,vol+foam,a),sl=surface(G,vol,a);
   if(foam>.003){const fp=wavy(below(G.inner,n,sf),n,sf,amp*.6,time);ctx.fillStyle=head;path(fp);ctx.fill();
    ctx.save();path(fp);ctx.clip();
    for(const [u,v,r,al] of FOAMB){const dd=sf+(sl-sf+.01)*v,x=tg[0]*u*wr*1.1+n[0]*dd,y=tg[1]*u*wr*1.1+n[1]*dd;const [X,Y]=P([x,y]);
     ctx.fillStyle=`rgba(255,255,255,${al})`;ctx.beginPath();ctx.arc(X,Y,r*H*.8,0,7);ctx.fill();ctx.strokeStyle=`rgba(170,150,110,${al*.35})`;ctx.lineWidth=.6;ctx.stroke()}
    ctx.restore();
    ctx.fillStyle=head;for(let i=0;i<14;i++){const u=(i/13-.5)*wr,x=tg[0]*u+n[0]*sf,y=tg[1]*u+n[1]*sf;const [X,Y]=P([x,y]);ctx.beginPath();ctx.arc(X,Y,H*(.006+.005*Math.sin(i*2.3)),0,7);ctx.fill()}}
   if(vol>.002){const bp=wavy(below(G.inner,n,sl),n,sl,amp,time);
    g=ctx.createLinearGradient(0,base-H,0,base-H*(1-G.bottom));g.addColorStop(0,c1);g.addColorStop(1,c2);
    ctx.globalAlpha=alpha*(d.water?1:.94);ctx.fillStyle=g;path(bp);ctx.fill();ctx.globalAlpha=alpha;
    if(d.haze){ctx.fillStyle=`rgba(255,238,205,${d.haze})`;path(bp);ctx.fill()} // cloudy beer
    // round glass: darker at the sides, a warm band where the light comes through
    g=ctx.createLinearGradient(cx-H*wr*.55,0,cx+H*wr*.55,0);
    g.addColorStop(0,'rgba(0,0,0,.34)');g.addColorStop(.18,'rgba(0,0,0,.06)');g.addColorStop(.42,'rgba(255,240,200,.16)');g.addColorStop(.55,'rgba(255,255,255,.03)');g.addColorStop(.85,'rgba(0,0,0,.1)');g.addColorStop(1,'rgba(0,0,0,.36)');
    ctx.fillStyle=g;path(bp);ctx.fill();
    const A=P([tg[0]*-.6+n[0]*sl,tg[1]*-.6+n[1]*sl]),B=P([tg[0]*.6+n[0]*sl,tg[1]*.6+n[1]*sl]);
    ctx.strokeStyle=d.water?'rgba(255,255,255,.55)':'rgba(255,255,255,.3)';ctx.lineWidth=1;ctx.beginPath();ctx.moveTo(...A);ctx.lineTo(...B);ctx.stroke();
    // bubbles rise against gravity and pop with a small fading ring at the top
    if(front&&!d.water){if(bubbles.length<(d.haze>.2?40:80)&&Math.random()<.9){const s=[-.3,.1,.35][(Math.random()*3)|0]*bw;bubbles.push({x:Math.random()<.7?s+(Math.random()-.5)*.004:(Math.random()-.5)*bw*1.6,y:G.bottom-.01,v:.12+Math.random()*.18,r:.0012+Math.random()*.0022,pop:0})}
     for(let i=bubbles.length-1;i>=0;i--){const b=bubbles[i];
      if(b.pop>0){b.pop+=fdt*5;if(b.pop>=1){bubbles.splice(i,1);continue}const [X,Y]=P([b.x,b.y]);
       ctx.strokeStyle=`rgba(255,250,230,${(1-b.pop)*.5})`;ctx.lineWidth=.7;ctx.beginPath();ctx.arc(X,Y,b.r*H*(1+b.pop*1.8),0,7);ctx.stroke();continue}
      b.x-=n[0]*b.v*fdt;b.y-=n[1]*b.v*fdt;
      if(dot([b.x,b.y],n)<sl+.002){b.pop=.001;const q=dot([b.x,b.y],n)-sl;b.x-=n[0]*q;b.y-=n[1]*q;continue}
      if(b.y<0||b.y>G.bottom+.01){bubbles.splice(i,1);continue}
      const [X,Y]=P([b.x,b.y]);ctx.fillStyle=id==='nts'?'rgba(230,200,160,.22)':'rgba(255,247,220,.7)';ctx.beginPath();ctx.arc(X,Y,b.r*H,0,7);ctx.fill()}}}
  }
  if(front)for(const y of laces){ctx.fillStyle='rgba(255,252,240,.16)';
   for(let i=0;i<26;i++){const x=(((i*.618+y*7)%1)-.5)*wr*.9,yy=y+Math.sin(i*2.9+y*50)*.012;const [X,Y]=P([x,yy]);ctx.beginPath();ctx.ellipse(X,Y,H*(.006+.006*((i*.37)%1)),H*.003,0,0,7);ctx.fill()}}
  if(front&&pourT>0){ctx.fillStyle=c1;const [X,Y]=P([0,0]);ctx.fillRect(X-3,Y-14,6,H*G.bottom*(1-vol)+14)}
  ctx.restore();
  // a solid base with the drink seen through it
  if(!G.stem){
   g=ctx.createLinearGradient(0,base-H*(1-G.bottom),0,base);g.addColorStop(0,vol>.05&&!d.water?c2+'66':'rgba(255,255,255,.08)');g.addColorStop(1,'rgba(255,255,255,.2)');
   ctx.fillStyle=g;path([[-bw,G.bottom],[bw,G.bottom],[bw*.985,1],[-bw*.985,1]]);ctx.fill();
   ctx.save();ctx.translate(cx,base-H*.004);ctx.scale(1,.12);ctx.strokeStyle='rgba(255,255,255,.35)';ctx.lineWidth=7;ctx.beginPath();ctx.arc(0,0,H*bw,0,Math.PI);ctx.stroke();ctx.restore()}
  if(id!=='water')printLogo(o,G);
  // condensation on the cold outside
  if(vol>.05){const lvl=surface(G,vol+foam,0);
   for(const dr of DROPS){const yy=dr.y*G.bottom;if(yy<lvl)continue;const hw=halfWidth(G,yy),phi=Math.asin(dr.u)+theta,c=Math.cos(phi);if(c<.15)continue;
    const X=cx+Math.sin(phi)*hw*H,Y=base-H+yy*H,rr=dr.r*H*(.6+.4*c);
    ctx.fillStyle=`rgba(255,255,255,${.1*dr.a})`;ctx.beginPath();ctx.ellipse(X,Y,rr*c,rr,0,0,7);ctx.fill();
    ctx.strokeStyle=`rgba(0,0,0,${.18*dr.a})`;ctx.lineWidth=.8;ctx.beginPath();ctx.ellipse(X,Y,rr*c,rr,0,.2,Math.PI-.2);ctx.stroke();
    ctx.fillStyle=`rgba(255,255,255,${.7*dr.a})`;ctx.beginPath();ctx.arc(X-rr*.35,Y-rr*.35,Math.max(.6,rr*.28),0,7);ctx.fill()}}
  // walls: bright outer edge, darker inner edge, long highlights following the curve
  ctx.lineJoin='round';
  ctx.strokeStyle='rgba(255,255,255,.55)';ctx.lineWidth=1.6;path(G.out);ctx.stroke();
  ctx.save();ctx.translate(cx,0);ctx.scale(.965,1);ctx.translate(-cx,0);ctx.strokeStyle='rgba(0,0,0,.18)';ctx.lineWidth=1;path(G.inner);ctx.stroke();ctx.restore();
  const streak=(f0,f1,y0,y1,al)=>{const ys=[];for(let k=0;k<=10;k++)ys.push(y0+(y1-y0)*k/10);
   g=ctx.createLinearGradient(0,base-H+y0*H,0,base-H+y1*H);g.addColorStop(0,'rgba(255,255,255,0)');g.addColorStop(.25,`rgba(255,255,255,${al})`);g.addColorStop(.8,`rgba(255,255,255,${al*.6})`);g.addColorStop(1,'rgba(255,255,255,0)');
   ctx.fillStyle=g;ctx.beginPath();ys.forEach((y,k)=>{const [X,Y]=P([halfWidth(G,y)*f0,y]);k?ctx.lineTo(X,Y):ctx.moveTo(X,Y)});ys.slice().reverse().forEach(y=>ctx.lineTo(...P([halfWidth(G,y)*f1,y])));ctx.closePath();ctx.fill()};
  const yb=G.bottom;streak(-.9,-.74,yb*.12,yb*.95,.32);streak(-.62,-.58,yb*.18,yb*.9,.18);streak(.7,.78,yb*.2,yb*.92,.14);
  const rw=G.right[0][0];
  ctx.save();ctx.translate(cx,base-H);ctx.scale(1,.1);ctx.lineWidth=9;
  ctx.strokeStyle='rgba(255,255,255,.22)';ctx.beginPath();ctx.arc(0,0,rw*H,Math.PI,2*Math.PI);ctx.stroke();
  ctx.strokeStyle='rgba(255,255,255,.7)';ctx.beginPath();ctx.arc(0,0,rw*H,0,Math.PI);ctx.stroke();ctx.restore();
  ctx.restore();
 }

 /* the app logo as a print on the glass: slices laid round the cylinder, fading towards the edges */
 function printLogo(o,G){
  const {cx,base,H,theta,alpha,id}=o,im=iconImg[id],y=G.stem?.3:G.bottom*.56,hw=halfWidth(G,y)*H,size=Math.min(H*.17,hw*1.05),span=Math.min(.75,size/hw),slices=18;
  const ok=im&&im.complete&&im.naturalWidth,Y=base-H+y*H-size/2;
  ctx.save();
  for(let s=0;s<slices;s++){const phi0=(s/slices*2-1)*span+theta,phi1=((s+1)/slices*2-1)*span+theta,c=Math.cos((phi0+phi1)/2);
   if(c<.12)continue;const x0=cx+Math.sin(phi0)*hw,x1=cx+Math.sin(phi1)*hw;if(x1<=x0)continue;
   ctx.globalAlpha=alpha*.86*Math.pow(c,.6);
   if(ok){const sw=im.naturalWidth/slices;ctx.drawImage(im,s*sw,0,sw,im.naturalHeight,x0,Y,x1-x0+.6,size)}
   else{ctx.fillStyle=(FALLBACK[id]||['#333'])[0];ctx.fillRect(x0,Y,x1-x0+.6,size)}}
  ctx.restore();
  if(!ok){const c=Math.cos(theta);if(c>.4){ctx.save();ctx.globalAlpha=alpha*c;ctx.fillStyle='#fff';ctx.font=`700 ${size*.45}px TLPHand,cursive`;ctx.textAlign='center';ctx.textBaseline='middle';ctx.fillText((FALLBACK[id]||['','·'])[1],cx+Math.sin(theta)*hw,base-H+y*H);ctx.restore()}}
  const g=ctx.createLinearGradient(cx-hw,0,cx+hw,0);g.addColorStop(.3,'rgba(255,255,255,0)');g.addColorStop(.38,`rgba(255,255,255,${.18*alpha})`);g.addColorStop(.46,'rgba(255,255,255,0)');
  ctx.fillStyle=g;ctx.fillRect(cx-hw,Y,hw*2,size);
 }

 /* the pour: a ribbon leaving the lip with some speed, arcing under gravity, thinning, shedding drops.
    Width and speed grow with the flow, so a steep tip gushes and a small one trickles. */
 function drawPour(lipX,lipY,H,dir,G2,rate,col){
  const w0=Math.min(H*.09,2+Math.sqrt(rate)*H*.07),sp=40+Math.sqrt(rate)*260,gr=900;
  const pts=[];for(let k=0;k<=24;k++){const s=k*.03;pts.push([lipX+dir[0]*sp*s+G2[0]*.5*gr*s*s,lipY+dir[1]*sp*s+G2[1]*.5*gr*s*s])}
  const side=sgn=>pts.map((p,k)=>{const q=pts[Math.min(k+1,pts.length-1)],r0=pts[Math.max(k-1,0)],dx=q[0]-r0[0],dy=q[1]-r0[1],l=Math.hypot(dx,dy)||1;
   const wk=w0*(1-k/pts.length*.65)*(1+.12*Math.sin(time*23+k*.9))/2;return[p[0]-dy/l*wk*sgn,p[1]+dx/l*wk*sgn]});
  const L=side(1),Rr=side(-1).reverse();
  ctx.save();ctx.fillStyle=col;ctx.beginPath();[...L,...Rr].forEach((p,i)=>i?ctx.lineTo(...p):ctx.moveTo(...p));ctx.closePath();ctx.fill();
  ctx.strokeStyle='rgba(255,255,255,.35)';ctx.lineWidth=Math.max(.8,w0*.12);ctx.beginPath();L.slice(0,16).forEach((p,i)=>i?ctx.lineTo(...p):ctx.moveTo(...p));ctx.stroke();ctx.restore();
  if(Math.random()<.5+rate){const e=pts[pts.length-1];drops.push({x:e[0],y:e[1],vx:dir[0]*sp*.5+(Math.random()-.5)*50,vy:dir[1]*sp*.5,r:w0*(.18+Math.random()*.22),c:col})}
 }

 function frame(t){
  // room closed: take the pint away (stops drawing and the motion sensor, and gives the pipe back)
  const room=pub.closest('#room');if(room&&room.hidden){listening++;pub.remove()}
  if(!pub.isConnected){removeEventListener('devicemotion',onMotion);return}
  const dt=Math.min(.05,(t-(last||t))/1000);last=t;fdt=dt;time+=dt;
  const w=pub.clientWidth,h=pub.clientHeight,k=Math.min(2,devicePixelRatio||1);
  if(cv.width!==Math.round(w*k)||cv.height!==Math.round(h*k)){cv.width=Math.round(w*k);cv.height=Math.round(h*k)}
  ctx.setTransform(k,0,0,k,0,0);ctx.clearRect(0,0,w,h);
  ctx.fillStyle='rgba(214,224,230,.13)';ctx.fillRect(0,0,w,h); // frosted pane (the view behind is blurred by CSS)

  calm+=(calmTo-calm)*Math.min(1,dt*1.4);const show=1-calm;foot.style.opacity=String(1-calm*.85);
  if(!dragging)pos+=(target-pos)*Math.min(1,dt*8);
  const front=mod(Math.round(pos));
  if(front!==cur){cur=front;listening++;calmTo=0;note.style.opacity='1';fresh(false);label()}
  const d=D(),G=GLASSES[d.glass];

  // the front drink: the surface follows gravity, quickly and only slightly sloshy
  let diff=(tiltA==null?0:tiltA)-ang;diff=Math.atan2(Math.sin(diff),Math.cos(diff));
  vel+=(diff*70-vel*10)*dt;ang+=vel*dt;ang=Math.atan2(Math.sin(ang),Math.cos(ang));
  if(pourT>0){pourT-=dt;V=Math.min(d.vol,V+dt*d.vol*.75);F=Math.min(d.head,F+dt*d.head*.9)}
  else if(V>.03){const keep=d.head*.35;if(F>keep)F=Math.max(keep,F-dt*.004)}else F=Math.max(0,F-dt*.05);
  if(shake>3&&V>.05&&!d.water){F=Math.min(d.head+.15,F+dt*.05*shake);shake*=.8}
  // over the lip: the further past it, the faster it comes out
  const cap=capacity(G,ang);flow=0;
  if(V+F>cap+.0005){const ex=V+F-cap,rate=6*Math.pow(ex,1.5)+.6*ex+.03,out=Math.min(ex,rate*dt);flow=out/dt;const fo=Math.min(F,out*Math.min(1,1.6*F/(V+F)));F-=fo;V=Math.max(0,V-(out-fo))}
  if(pourT<=0&&V>.03){const top=surface(G,V+F,0);if(lastLace<0)lastLace=top;else if(top-lastLace>.08&&laces.length<8){laces.push(top-.006);lastLace=top}}
  if(Math.abs(ang)<.45)needUpright=false; // stand the glass up once before it can open anything again
  if(!done&&!emptying&&!needUpright&&pourT<=0&&V<.012&&F<.02){emptying=true;note.textContent=d.water?'':'last orders';setTimeout(()=>{emptying=false;if(pub.isConnected&&!done)go()},500)}

  // lazy Susan: the front glass big and centred, the others round the back
  const floorY=h-64,H0=Math.min(floorY-96,w*1.25),cx=w/2,spread=w*.42;
  ctx.save();ctx.globalAlpha=show;ctx.translate(cx,floorY-h*.035);ctx.scale(1,.15);ctx.fillStyle='rgba(255,255,255,.05)';ctx.strokeStyle='rgba(255,255,255,.12)';ctx.lineWidth=6;
  ctx.beginPath();ctx.arc(0,0,w*.47,0,7);ctx.fill();ctx.stroke();ctx.restore();
  const order=services.map((s,i)=>{const th=(i-pos)*2*Math.PI/N;return{i,th,z:Math.cos(th)}}).sort((a,b)=>a.z-b.z);
  for(const gl of order){const z=(gl.z+1)/2,sc=.42+.58*z*z;
   drawGlass({cx:cx+Math.sin(gl.th)*spread,base:floorY-(1-z)*h*.075,H:H0*sc,theta:gl.th,alpha:(.4+.6*z)*show,id:services[gl.i][0],front:gl.i===cur&&z>.97,a:ang})}
  // the pour, then the drops it sheds
  ctx.save();ctx.globalAlpha=show;
  if(flow>.01){const lip=lowLip(G,ang),X=cx+lip[0]*H0,Y=floorY-H0+lip[1]*H0,G2=[Math.sin(ang),Math.cos(ang)];
   const side=lip[0]>0?1:-1,dir=[side*.7+G2[0]*.5,G2[1]*.5],l=Math.hypot(dir[0],dir[1])||1;
   drawPour(X,Y,H0,[dir[0]/l,dir[1]/l],G2,flow,F>.01?d.c[2]:d.c[0])}
  for(let i=drops.length-1;i>=0;i--){const q=drops[i];q.vx+=900*dt*Math.sin(ang);q.vy+=900*dt*Math.cos(ang);q.x+=q.vx*dt;q.y+=q.vy*dt;
   if(q.y>h+20||q.x<-20||q.x>w+20||q.y<-60){drops.splice(i,1);continue}ctx.fillStyle=q.c;ctx.beginPath();ctx.arc(q.x,q.y,q.r,0,7);ctx.fill()}
  if(drops.length>120)drops.splice(0,drops.length-120);
  ctx.restore();
  hint.textContent=motion?'drag to turn · tip to drink':'drag to turn';
  if(window.__tlpPubDebug)pub.dataset.state=[V.toFixed(3),F.toFixed(3),ang.toFixed(2),cur,pos.toFixed(2),flow.toFixed(3)].join(' ');
  requestAnimationFrame(frame);
 }
 requestAnimationFrame(frame);
 return true;
}
window.TLPPub={mount,
 icons:map=>{if(map&&typeof map==='object')for(const [k,v] of Object.entries(map))if(typeof v==='string'&&v.startsWith('data:image/png;base64,')){icons[k]=v;const im=new Image();im.src=v;iconImg[k]=im}return true},
 /* shaped tilt from the home page: only until the phone's own motion events arrive */
 tilt:(beta,gamma)=>{if(Number.isFinite(gamma)&&!motionSeen)tiltA=gamma*Math.PI/180*.8},
 /* tests: set gravity directly (screen x right, y up, m/s²) */
 _gravity:(x,y)=>{motionSeen=true;tiltA=Math.atan2(-x,y)}};
})();
