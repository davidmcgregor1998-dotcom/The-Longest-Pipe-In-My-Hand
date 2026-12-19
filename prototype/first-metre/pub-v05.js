/* Listening as a pint (iBeer, after Hottrix's 2008 app; drawn fresh, 19 Dec).
   The whole room is one glass of beer, one beer per music app (Spotify a pale lager, Bandcamp an
   amber ale, NTS a stout, SoundCloud a hazy orange IPA), the app's icon printed on the glass.
   The beer stays level with the world however the phone is held (real gravity from the phone);
   tip it like a pint and it runs out over the lower rim: you're drinking it. Empty glass = that
   app opens. Swipe for another beer, tap an empty glass for a fresh pour, shake for more head,
   double-tap (or "open now") to skip the drinking. Decoration around a plain choice. */
(function(){
'use strict';
const css=`#room:has(.pub){overflow:hidden;background:#0b0603}
#room:has(.pub) #back,#room:has(.pub) #roomTitle{position:relative;z-index:3;color:#f1dfbd!important;text-shadow:0 1px 0 #000}
#room:has(.pub) #back{background:none!important;border:0!important;box-shadow:none!important;font:400 26px/1 Georgia,serif;min-width:48px;min-height:44px}
#room:has(.pub) #roomTitle{font:600 15px/1 Georgia,serif;letter-spacing:.32em;text-transform:uppercase;text-align:center;margin:6px 0 0}
.pub{position:absolute;inset:0;z-index:1;touch-action:none}
.pub canvas{position:absolute;inset:0;width:100%;height:100%;display:block}
.pub-foot{position:absolute;left:0;right:0;bottom:8px;z-index:2;display:flex;justify-content:space-between;align-items:center;padding:0 14px;font:400 11px/1.2 Georgia,serif;color:rgba(241,223,189,.62)}
.pub-foot button{background:none!important;border:0!important;box-shadow:none!important;color:#f1dfbd;font:600 12px/1 Georgia,serif;letter-spacing:.06em;padding:10px 4px;min-height:40px}
.pub-dots{display:flex;gap:2px}
.pub-dots button{width:26px;min-width:26px;padding:10px 0;color:rgba(241,223,189,.35);font-size:15px}
.pub-dots button[aria-current="true"]{color:#f1dfbd}
.pub-status{position:absolute;left:0;right:0;top:46%;text-align:center;z-index:2;font:italic 400 15px/1.3 Georgia,serif;color:#f6ead0;text-shadow:0 1px 3px #000;pointer-events:none}`;
const FALLBACK={spotify:['#1ed760','≋'],bandcamp:['#1da0c3','bc'],nts:['#111','NTS'],soundcloud:['#ff5500','☁']};
// beer, deep beer, head
const BEER={spotify:['#f7d35a','#c98d16','#fbf6ea','Pale lager'],bandcamp:['#e0943a','#7c3a0c','#f6ead2','Amber ale'],
 nts:['#3a1f0e','#0c0604','#e4cfa6','Stout'],soundcloud:['#f6aa4a','#c4621a','#fbf1de','Hazy IPA']};
let icons={},styled=false,tiltA=null,motionSeen=false;
const iconImg={};
/* a tall pint in unit coordinates (x: -.5….5 of the glass width, y: 0 rim … 1 base); rim is the open top edge */
// x is in units of the glass height, so angles are true; r = width / height
const glassFor=r=>[[-.5*r,0],[.5*r,0],[.43*r,1],[-.43*r,1]];
let GLASS=glassFor(.57),RIM=[GLASS[0],GLASS[1]],FULL=0;
const dot=(p,n)=>p[0]*n[0]+p[1]*n[1];
/* part of the glass below a surface: points whose height along gravity n is ≥ d */
function below(poly,n,d){const out=[];
 for(let i=0;i<poly.length;i++){const a=poly[i],b=poly[(i+1)%poly.length],da=dot(a,n)-d,db=dot(b,n)-d;
  if(da>=0)out.push(a);
  if((da>=0)!==(db>=0)){const t=da/(da-db);out.push([a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t])}}
 return out}
function area(p){let s=0;for(let i=0;i<p.length;i++){const a=p[i],b=p[(i+1)%p.length];s+=a[0]*b[1]-b[0]*a[1]}return Math.abs(s)/2}
FULL=area(GLASS);
function setGlass(r){if(Math.abs(GLASS[1][0]*2-r)<1e-6)return;GLASS=glassFor(r);RIM=[GLASS[0],GLASS[1]];FULL=area(GLASS)}
const gdir=a=>[Math.sin(a),Math.cos(a)];          // gravity in glass coordinates (y down), a=0 upright
function surface(vol,a){const n=gdir(a);let lo=Infinity,hi=-Infinity;for(const p of GLASS){const q=dot(p,n);lo=Math.min(lo,q);hi=Math.max(hi,q)}
 if(vol<=0)return hi;if(vol>=1)return lo;
 for(let k=0;k<30;k++){const m=(lo+hi)/2;if(area(below(GLASS,n,m))/FULL>vol)lo=m;else hi=m}return(lo+hi)/2}
/* most the open glass can hold at this angle: up to the lower lip of the rim */
function capacity(a){const n=gdir(a),lip=Math.max(dot(RIM[0],n),dot(RIM[1],n));return area(below(GLASS,n,lip))/FULL}
function lowLip(a){const n=gdir(a);return dot(RIM[0],n)>=dot(RIM[1],n)?RIM[0]:RIM[1]}

function mount(body,services,dispatch,status){
 if(!styled){const s=document.createElement('style');s.textContent=css;document.head.append(s);styled=true}
 const pub=document.createElement('div');pub.className='pub';pub.dataset.fog='off';
 const cv=document.createElement('canvas');pub.append(cv);
 const note=document.createElement('div');note.className='pub-status';note.setAttribute('aria-live','polite');pub.append(note);
 const foot=document.createElement('div');foot.className='pub-foot';
 const dots=document.createElement('div');dots.className='pub-dots';
 const open=document.createElement('button');open.type='button';open.textContent='open now ↗';
 const hint=document.createElement('span');hint.textContent='tip to drink · swipe';
 foot.append(dots,hint,open);pub.append(foot);
 for(const [id] of services)if(icons[id]&&!iconImg[id]){const im=new Image();im.src=icons[id];iconImg[id]=im}

 let emptying=false,needUpright=false,cur=0,V=.8,F=.09,ang=0,vel=0,pourT=0,flow=0,done=false,slide=0,last=0,motion=false,shake=0;
 const bubbles=[];
 const dotBtns=services.map(([id,name],i)=>{const b=document.createElement('button');b.type='button';b.textContent='●';b.setAttribute('aria-label',BEER[id]?.[3]+' · '+name);b.onclick=()=>choose(i);dots.append(b);return b});
 function mark(){dotBtns.forEach((b,i)=>b.setAttribute('aria-current',String(i===cur)));open.setAttribute('aria-label','Open '+services[cur][1]+' now')}
 function fresh(){V=0;F=0;pourT=1.25;done=false;emptying=false;note.textContent=''}
 function choose(i){if(i===cur&&!done)return;cur=(i+services.length)%services.length;slide=0;fresh();mark()}
 function go(){const [id,name]=services[cur];done=true;needUpright=true;
  if(window.TLPCapabilities?.musicServices?.includes(id)&&dispatch('openMusicService',{service:id})){note.textContent='';setTimeout(()=>{if(pub.isConnected)fresh()},1600);return}
  note.textContent=name+' opens on the phone.'}
 open.onclick=go;
 mark();fresh();

 // gestures: swipe = another beer, tap empty glass = pour, double tap = open now
 let down=null,lastTap=0;
 pub.addEventListener('pointerdown',e=>{if(e.target.closest('button'))return;down={x:e.clientX,y:e.clientY,t:performance.now()}});
 pub.addEventListener('pointermove',e=>{if(down)slide=(e.clientX-down.x)/Math.max(1,pub.clientWidth)});
 pub.addEventListener('pointerup',e=>{if(!down)return;const dx=e.clientX-down.x,dy=e.clientY-down.y,dt=performance.now()-down.t;down=null;
  if(Math.abs(dx)>50&&Math.abs(dx)>Math.abs(dy)*1.3){choose(cur+(dx<0?1:-1));return}slide=0;
  if(Math.abs(dx)<12&&Math.abs(dy)<12&&dt<350){const now=performance.now();if(now-lastTap<330){lastTap=0;go();return}lastTap=now;
   setTimeout(()=>{if(lastTap===now&&V+F<.35&&pourT<=0)fresh()},340)}});
 pub.addEventListener('pointercancel',()=>{down=null;slide=0});

 // real gravity from the phone (the shaped tilt used elsewhere isn't level with the world)
 function onMotion(e){const g=e.accelerationIncludingGravity;if(!g||!Number.isFinite(g.x)||!Number.isFinite(g.y))return;
  if(!pub.isConnected){removeEventListener('devicemotion',onMotion);return}
  motion=true;motionSeen=true;const m=Math.hypot(g.x,g.y);if(m>2.5)tiltA=Math.atan2(-g.x,g.y);
  const z=Number.isFinite(g.z)?g.z:0;shake=Math.max(shake*.9,Math.abs(Math.hypot(g.x,g.y,z)-9.81))}
 addEventListener('devicemotion',onMotion);

 body.append(pub);
 const ctx=cv.getContext('2d');
 const rnd=(s=>()=>(s=(s*16807)%2147483647)/2147483647)(7);
 const lights=Array.from({length:30},()=>({x:rnd(),y:rnd(),r:10+rnd()*28,h:rnd()<.7?[255,180,90]:[255,232,190],a:.12+rnd()*.22}));
 const seeds=[-.12,.03,.15];

 function frame(t){
  if(!pub.isConnected){removeEventListener('devicemotion',onMotion);return}
  const dt=Math.min(.05,(t-(last||t))/1000);last=t;
  const w=pub.clientWidth,h=pub.clientHeight,k=Math.min(2,devicePixelRatio||1);
  if(cv.width!==Math.round(w*k)||cv.height!==Math.round(h*k)){cv.width=Math.round(w*k);cv.height=Math.round(h*k)}
  ctx.setTransform(k,0,0,k,0,0);
  const [id]=services[cur],[c1,c2,head]=BEER[id]||BEER.bandcamp;

  // the pub behind, out of focus
  let g=ctx.createLinearGradient(0,0,0,h);g.addColorStop(0,'#24130a');g.addColorStop(.7,'#120904');g.addColorStop(1,'#070302');
  ctx.fillStyle=g;ctx.fillRect(0,0,w,h);
  for(const L of lights){const x=L.x*w,y=L.y*h*.8,a=L.a*(.85+.15*Math.sin(t/1100+L.x*30));
   const rg=ctx.createRadialGradient(x,y,0,x,y,L.r);rg.addColorStop(0,`rgba(${L.h},${a})`);rg.addColorStop(.7,`rgba(${L.h},${a*.5})`);rg.addColorStop(1,`rgba(${L.h},0)`);
   ctx.fillStyle=rg;ctx.beginPath();ctx.arc(x,y,L.r,0,7);ctx.fill()}

  {const tp=Math.max(h*.15,90),ww=Math.min(w*.8,h*.5);setGlass(ww/Math.max(1,Math.min(h-tp-58,ww*1.75)))}
  // physics: the surface follows gravity with a little slosh; beyond the lip it pours out
  const target=tiltA==null?0:tiltA;
  let diff=target-ang;diff=Math.atan2(Math.sin(diff),Math.cos(diff));
  vel+=(diff*34-vel*4.6)*dt;ang+=vel*dt;ang=Math.atan2(Math.sin(ang),Math.cos(ang));
  if(pourT>0){pourT-=dt;V=Math.min(.8,V+dt*.72);F=Math.min(.11,F+dt*.12)}
  else if(V>.03){if(F>.025)F=Math.max(.025,F-dt*.006)}else F=Math.max(0,F-dt*.05); // the head settles, never grows back by itself
  if(shake>3&&V>.05){F=Math.min(.22,F+dt*.05*shake);shake*=.8}
  const cap=capacity(ang);flow=0;
  if(V+F>cap+.001){const out=Math.min(V+F-cap,dt*(.18+1.2*(V+F-cap)));flow=out/dt;const fo=Math.min(F,out);F-=fo;V=Math.max(0,V-(out-fo))}
  if(Math.abs(ang)<.45)needUpright=false; // stand the glass up once before it can open anything again
  if(!done&&!emptying&&!needUpright&&pourT<=0&&V<.012&&F<.02){emptying=true;note.textContent='last orders…';setTimeout(()=>{emptying=false;if(pub.isConnected&&!done)go()},500)}

  // the glass: big, the whole room; a swipe slides it aside
  const top=Math.max(h*.15,90),gw=Math.min(w*.8,h*.5),gh=Math.min(h-top-58,gw*1.75),cx=w/2+slide*w*.6;
  setGlass(gw/gh);const R=gw/gh;
  const P=p=>[cx+p[0]*gh,top+p[1]*gh];
  const path=poly=>{ctx.beginPath();poly.map(P).forEach((p,i)=>i?ctx.lineTo(...p):ctx.moveTo(...p));ctx.closePath()};
  ctx.save();path(GLASS);ctx.clip();
  ctx.fillStyle='rgba(255,240,220,.05)';ctx.fillRect(cx-gw,top,gw*2,gh);
  const wob=Math.sin(t/170)*vel*.03,a=ang+wob,n=gdir(a);
  if(V+F>.002){
   ctx.fillStyle=head;path(below(GLASS,n,surface(V+F,a)));ctx.fill();
   // foam texture
   if(F>.004){const sf=surface(V+F,a),sl=surface(V,a);ctx.fillStyle='rgba(255,255,255,.35)';
    for(let i=0;i<60;i++){const u=((i*.6180339)%1)-.5,v=((i*.4142)%1); // spread along the surface
     const tx=n[1],ty=-n[0],dd=sf+(sl-sf)*v;const x=tx*u*.62+n[0]*dd,y=ty*u*.62+n[1]*dd;
     const [X,Y]=P([x,y]);ctx.beginPath();ctx.arc(X,Y,1+((i*7)%3),0,7);ctx.fill()}}
   if(V>.002){const sl=surface(V,a);
    g=ctx.createLinearGradient(0,top,0,top+gh);g.addColorStop(0,c1);g.addColorStop(1,c2);
    ctx.fillStyle=g;path(below(GLASS,n,sl));ctx.fill();
    // bubbles: steady streams from the base and a few strays, rising against gravity
    if(bubbles.length<70&&Math.random()<.9){const s=seeds[(Math.random()*seeds.length)|0];bubbles.push({x:Math.random()<.7?s+(Math.random()-.5)*.01:(Math.random()-.5)*.42,y:.97,v:.14+Math.random()*.22,r:.6+Math.random()*1.4})}
    ctx.fillStyle=id==='nts'?'rgba(230,200,160,.25)':'rgba(255,246,215,.75)';
    for(let i=bubbles.length-1;i>=0;i--){const b=bubbles[i];b.x-=n[0]*b.v*dt;b.y-=n[1]*b.v*dt;
     if(dot([b.x,b.y],n)<sl||b.y<0||b.y>1.02||Math.abs(b.x)>.3){bubbles.splice(i,1);continue}
     const [X,Y]=P([b.x,b.y]);ctx.beginPath();ctx.arc(X,Y,b.r,0,7);ctx.fill()}}
  }
  if(pourT>0){ctx.fillStyle=c1;const [X,Y]=P([0,0]);ctx.fillRect(X-3,Y-12,6,gh*(1-V)+12)}
  // the app's mark, printed on the glass in white enamel
  const im=iconImg[id];const lw=gw*.34,[lx,ly]=P([0,.58]);
  ctx.globalAlpha=.88;ctx.fillStyle='rgba(255,255,255,.85)';ctx.beginPath();ctx.arc(lx,ly,lw*.62,0,7);ctx.fill();
  if(im&&im.complete&&im.naturalWidth){ctx.save();ctx.beginPath();ctx.arc(lx,ly,lw*.5,0,7);ctx.clip();ctx.drawImage(im,lx-lw/2,ly-lw/2,lw,lw);ctx.restore()}
  else{const [bg,m]=FALLBACK[id]||['#333','·'];ctx.fillStyle=bg;ctx.beginPath();ctx.arc(lx,ly,lw*.5,0,7);ctx.fill();ctx.fillStyle='#fff';ctx.font=`700 ${lw*.32}px Georgia,serif`;ctx.textAlign='center';ctx.textBaseline='middle';ctx.fillText(m,lx,ly)}
  ctx.globalAlpha=1;ctx.fillStyle='rgba(255,255,255,.8)';ctx.font=`600 ${Math.max(11,gw*.06)}px Georgia,serif`;ctx.textAlign='center';ctx.textBaseline='alphabetic';
  ctx.fillText((services[cur][1]+' · '+(BEER[id]?.[3]||'')).toUpperCase(),lx,ly+lw*.62+gw*.08);
  ctx.restore();
  // glass: thick base, rim, sides and long highlights
  ctx.strokeStyle='rgba(255,250,240,.5)';ctx.lineWidth=2;path(GLASS);ctx.stroke();
  ctx.fillStyle='rgba(255,250,240,.12)';path([[-.43*R,.955],[.43*R,.955],[.43*R,1],[-.43*R,1]]);ctx.fill();
  ctx.strokeStyle='rgba(255,255,255,.7)';ctx.lineWidth=1.2;ctx.beginPath();ctx.moveTo(...P([-.5*R,0]));ctx.lineTo(...P([.5*R,0]));ctx.stroke();
  ctx.fillStyle='rgba(255,255,255,.16)';path([[-.44*R,.04],[-.37*R,.04],[-.33*R,.93],[-.38*R,.93]]);ctx.fill();
  ctx.fillStyle='rgba(255,255,255,.07)';path([[.3*R,.05],[.34*R,.05],[.31*R,.9],[.28*R,.9]]);ctx.fill();
  // pouring over the lip: a stream falling with gravity, off the screen
  if(flow>.02){const lip=P(lowLip(a)),G=[Math.sin(ang),Math.cos(ang)];const len=h*1.2;
   ctx.strokeStyle=F>.01?head:c1;ctx.lineCap='round';ctx.lineWidth=Math.min(14,2+flow*22);
   ctx.beginPath();ctx.moveTo(...lip);ctx.quadraticCurveTo(lip[0]+G[0]*len*.25-G[1]*12,lip[1]+G[1]*len*.25+G[0]*12,lip[0]+G[0]*len,lip[1]+G[1]*len);ctx.stroke()}
  hint.textContent=motion?'tip to drink · swipe':'swipe for another';
  if(window.__tlpPubDebug)pub.dataset.state=[V.toFixed(3),F.toFixed(3),ang.toFixed(2),capacity(ang).toFixed(3),done,emptying].join(' ');
  requestAnimationFrame(frame);
 }
 requestAnimationFrame(frame);
 return true;
}
window.TLPPub={mount,
 icons:map=>{if(map&&typeof map==='object')for(const [k,v] of Object.entries(map))if(typeof v==='string'&&v.startsWith('data:image/png;base64,')){icons[k]=v;const im=new Image();im.src=v;iconImg[k]=im}return true},
 /* shaped tilt from the home page: only used until the phone's own motion events arrive */
 tilt:(beta,gamma)=>{if(Number.isFinite(gamma)&&!motionSeen)tiltA=gamma*Math.PI/180*.8},
 /* tests: set gravity directly (screen x right, y up, m/s²) */
 _gravity:(x,y)=>{motionSeen=true;tiltA=Math.atan2(-x,y)}};
})();
