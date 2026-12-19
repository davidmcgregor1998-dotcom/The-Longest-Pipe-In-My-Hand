/* Listening as a pint (after iBeer, Hottrix 2008; drawn fresh). Four nonic pints stand on a lazy
   Susan behind the frosted window, one beer per music app (Spotify a pale lager, Bandcamp an amber
   ale, NTS a stout, SoundCloud a hazy orange IPA), each with the app's logo printed on the glass.
   Drag left/right to swivel the tray; it settles on the nearest glass. The front beer stays level
   with the world (the phone's own gravity); tip the phone like a pint and it runs out over the lip:
   you're drinking it. Empty glass = that app opens. Tap an empty glass for a fresh pour, shake for
   more head, double-tap (or "open now") to skip the drinking. */
(function(){
'use strict';
const css=`#room:has(.pub){overflow:hidden;background:transparent!important}
#room:has(.pub) #roomTitle{display:none!important}
#room:has(.pub) #back{position:relative;z-index:3;background:none!important;border:0!important;box-shadow:none!important;color:rgba(255,255,255,.82)!important;font:500 34px/1 TLPHand,cursive;min-width:48px;min-height:44px;text-shadow:0 1px 3px rgba(0,0,0,.35)}
body:has(.pub) #pipe{opacity:0!important;transition:opacity .3s}
.pub{position:absolute;inset:0;z-index:1;touch-action:none;-webkit-backdrop-filter:blur(7px) saturate(.85);backdrop-filter:blur(7px) saturate(.85)}
.pub canvas{position:absolute;inset:0;width:100%;height:100%;display:block}
.pub-foot{position:absolute;left:0;right:0;bottom:6px;z-index:2;display:flex;justify-content:space-between;align-items:center;padding:0 16px;font:500 19px/1 TLPHand,cursive;color:rgba(255,255,255,.7);text-shadow:0 1px 3px rgba(0,0,0,.3)}
.pub-foot button{background:none!important;border:0!important;box-shadow:none!important;color:rgba(255,255,255,.88);font:700 21px/1 TLPHand,cursive;padding:10px 2px;min-height:42px}
.pub-status{position:absolute;left:0;right:0;top:40%;text-align:center;z-index:2;font:700 30px/1.2 TLPHand,cursive;color:rgba(255,255,255,.9);text-shadow:0 1px 4px rgba(0,0,0,.4);pointer-events:none}`;
const FALLBACK={spotify:['#1ed760','≋'],bandcamp:['#1da0c3','bc'],nts:['#111','N'],soundcloud:['#ff5500','☁']};
// beer top, beer deep, head
const BEER={spotify:['#f8d65c','#c88a14','#fbf7ec'],bandcamp:['#e39a3e','#7a380b','#f7ecd5'],nts:['#3b200f','#0b0503','#e6d2ab'],soundcloud:['#f7ae4e','#c4621a','#fcf3e2']};
let icons={},styled=false,tiltA=null,motionSeen=false;
const iconImg={};
const R=.6; // glass width / height
/* inside of a nonic pint, in glass heights (y 0 rim … .93 top of the solid base); the rim is the first edge */
const GLASS=[[-.47,0],[.47,0],[.5,.1],[.485,.17],[.405,.93],[-.405,.93],[-.485,.17],[-.5,.1]].map(p=>[p[0]*R,p[1]]);
const OUT=[[-.47,0],[.47,0],[.5,.1],[.485,.17],[.405,.935],[.4,1],[-.4,1],[-.405,.935],[-.485,.17],[-.5,.1]].map(p=>[p[0]*R,p[1]]);
const RIGHT=OUT.filter(p=>p[0]>0).sort((a,b)=>a[1]-b[1]);
const RIM=[GLASS[0],GLASS[1]];
const dot=(p,n)=>p[0]*n[0]+p[1]*n[1];
function below(poly,n,d){const out=[];
 for(let i=0;i<poly.length;i++){const a=poly[i],b=poly[(i+1)%poly.length],da=dot(a,n)-d,db=dot(b,n)-d;
  if(da>=0)out.push(a);
  if((da>=0)!==(db>=0)){const t=da/(da-db);out.push([a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t])}}
 return out}
function area(p){let s=0;for(let i=0;i<p.length;i++){const a=p[i],b=p[(i+1)%p.length];s+=a[0]*b[1]-b[0]*a[1]}return Math.abs(s)/2}
const FULL=area(GLASS);
const gdir=a=>[Math.sin(a),Math.cos(a)];
function surface(vol,a){const n=gdir(a);let lo=Infinity,hi=-Infinity;for(const p of GLASS){const q=dot(p,n);lo=Math.min(lo,q);hi=Math.max(hi,q)}
 if(vol<=0)return hi;if(vol>=1)return lo;
 for(let k=0;k<30;k++){const m=(lo+hi)/2;if(area(below(GLASS,n,m))/FULL>vol)lo=m;else hi=m}return(lo+hi)/2}
function capacity(a){const n=gdir(a),lip=Math.max(dot(RIM[0],n),dot(RIM[1],n));return area(below(GLASS,n,lip))/FULL}
function lowLip(a){const n=gdir(a);return dot(RIM[0],n)>=dot(RIM[1],n)?RIM[0]:RIM[1]}
function halfWidth(y){for(let i=0;i<RIGHT.length-1;i++){const a=RIGHT[i],b=RIGHT[i+1];if(y>=a[1]&&y<=b[1]){const t=(y-a[1])/((b[1]-a[1])||1);return a[0]+(b[0]-a[0])*t}}return RIGHT[RIGHT.length-1][0]}
const rand=s=>()=>(s=(s*16807)%2147483647)/2147483647;
const r1=rand(11),FOAMB=Array.from({length:110},()=>[r1()-.5,r1(),.004+r1()*.012,.25+r1()*.5]);
const r2=rand(23),DROPS=Array.from({length:70},()=>({u:(r2()*2-1)*.92,y:.2+r2()*.72,r:.004+r2()*.009,a:.4+r2()*.5}));

function mount(body,services,dispatch,status){
 if(!styled){const s=document.createElement('style');s.textContent=css;document.head.append(s);styled=true}
 const N=services.length;
 const pub=document.createElement('div');pub.className='pub';pub.dataset.fog='off';
 const cv=document.createElement('canvas');pub.append(cv);
 const note=document.createElement('div');note.className='pub-status';note.setAttribute('aria-live','polite');pub.append(note);
 const foot=document.createElement('div');foot.className='pub-foot';
 const hint=document.createElement('span');
 const open=document.createElement('button');open.type='button';open.textContent='open now →';
 foot.append(hint,open);pub.append(foot);
 for(const [id] of services)if(icons[id]&&!iconImg[id]){const im=new Image();im.src=icons[id];iconImg[id]=im}

 let pos=0,target=0,cur=0,V=.8,F=.08,ang=0,vel=0,pourT=0,flow=0,done=false,emptying=false,needUpright=false,last=0,motion=false,shake=0;
 const laces=[];let lastLace=-1;
 const bubbles=[];
 const mod=i=>((i%N)+N)%N;
 function fresh(pour){V=pour?0:.8;F=pour?0:.08;pourT=pour?1.25:0;done=false;emptying=false;laces.length=0;lastLace=-1;note.textContent=''}
 function label(){open.setAttribute('aria-label','Open '+services[cur][1]+' now');pub.setAttribute('aria-label',services[cur][1]+': drag to turn, tip to drink')}
 function go(){const [id,name]=services[cur];done=true;needUpright=true;
  if(window.TLPCapabilities?.musicServices?.includes(id)&&dispatch('openMusicService',{service:id})){note.textContent='';setTimeout(()=>{if(pub.isConnected)fresh(true)},1600);return}
  note.textContent=name+' opens on the phone'}
 open.onclick=go;label();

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

 // real gravity from the phone (the shaped tilt used elsewhere isn't level with the world)
 function onMotion(e){const g=e.accelerationIncludingGravity;if(!g||!Number.isFinite(g.x)||!Number.isFinite(g.y))return;
  if(!pub.isConnected){removeEventListener('devicemotion',onMotion);return}
  motion=true;motionSeen=true;if(Math.hypot(g.x,g.y)>2.5)tiltA=Math.atan2(-g.x,g.y);
  const z=Number.isFinite(g.z)?g.z:0;shake=Math.max(shake*.9,Math.abs(Math.hypot(g.x,g.y,z)-9.81))}
 addEventListener('devicemotion',onMotion);

 body.append(pub);
 const ctx=cv.getContext('2d');

 function drawGlass(o){
  const {cx,base,H,theta,alpha,id,front}=o,[c1,c2,head]=BEER[id]||BEER.bandcamp;
  const vol=front?V:.8,foam=front?F:.07,a=o.a;
  const P=p=>[cx+p[0]*H,base-H+p[1]*H];
  const path=poly=>{ctx.beginPath();poly.map(P).forEach((p,i)=>i?ctx.lineTo(...p):ctx.moveTo(...p));ctx.closePath()};
  ctx.save();ctx.globalAlpha=alpha;
  // shadow on the tray
  let g=ctx.createRadialGradient(cx,base,0,cx,base,H*.38);g.addColorStop(0,'rgba(0,0,0,.32)');g.addColorStop(1,'rgba(0,0,0,0)');
  ctx.save();ctx.translate(cx,base);ctx.scale(1,.16);ctx.translate(-cx,-base);ctx.fillStyle=g;ctx.beginPath();ctx.arc(cx,base,H*.38,0,7);ctx.fill();ctx.restore();
  // the glass body: a faint cool tint
  path(OUT);ctx.fillStyle='rgba(235,242,246,.07)';ctx.fill();
  // the beer
  const n=gdir(a),tg=[n[1],-n[0]];ctx.save();path(GLASS);ctx.clip();
  if(vol+foam>.002){
   const sf=surface(vol+foam,a),sl=surface(vol,a);
   ctx.fillStyle=head;path(below(GLASS,n,sf));ctx.fill();
   if(foam>.003){ctx.save();path(below(GLASS,n,sf));ctx.clip();
    for(const [u,v,r,al] of FOAMB){const d=sf+(sl-sf+.01)*v,x=tg[0]*u*R*1.1+n[0]*d,y=tg[1]*u*R*1.1+n[1]*d;const [X,Y]=P([x,y]);
     ctx.fillStyle=`rgba(255,255,255,${al})`;ctx.beginPath();ctx.arc(X,Y,r*H,0,7);ctx.fill();ctx.strokeStyle=`rgba(170,150,110,${al*.35})`;ctx.lineWidth=.6;ctx.stroke()}
    ctx.restore();
    // a domed, uneven top to the head
    ctx.fillStyle=head;for(let i=0;i<14;i++){const u=(i/13-.5)*R,x=tg[0]*u+n[0]*sf,y=tg[1]*u+n[1]*sf;const [X,Y]=P([x,y]);ctx.beginPath();ctx.arc(X,Y,H*(.008+.006*Math.sin(i*2.3)),0,7);ctx.fill()}}
   if(vol>.002){const bp=below(GLASS,n,sl);
    g=ctx.createLinearGradient(0,base-H,0,base);g.addColorStop(0,c1);g.addColorStop(1,c2);
    ctx.globalAlpha=alpha*.94;ctx.fillStyle=g;path(bp);ctx.fill();ctx.globalAlpha=alpha;
    // round glass: darker at the sides, a warm band where the light comes through
    g=ctx.createLinearGradient(cx-H*R*.5,0,cx+H*R*.5,0);
    g.addColorStop(0,'rgba(0,0,0,.34)');g.addColorStop(.18,'rgba(0,0,0,.06)');g.addColorStop(.42,'rgba(255,240,200,.16)');g.addColorStop(.55,'rgba(255,255,255,.03)');g.addColorStop(.85,'rgba(0,0,0,.1)');g.addColorStop(1,'rgba(0,0,0,.36)');
    ctx.fillStyle=g;path(bp);ctx.fill();
    // meniscus
    const A=P([tg[0]*-.6+n[0]*sl,tg[1]*-.6+n[1]*sl]),B=P([tg[0]*.6+n[0]*sl,tg[1]*.6+n[1]*sl]);
    ctx.strokeStyle='rgba(255,255,255,.3)';ctx.lineWidth=1;ctx.beginPath();ctx.moveTo(...A);ctx.lineTo(...B);ctx.stroke();
    if(front){if(bubbles.length<80&&Math.random()<.9){const s=[-.08,.02,.1][(Math.random()*3)|0];bubbles.push({x:Math.random()<.7?s+(Math.random()-.5)*.006:(Math.random()-.5)*.4,y:.92,v:.13+Math.random()*.2,r:.0012+Math.random()*.0025})}
     ctx.fillStyle=id==='nts'?'rgba(230,200,160,.22)':'rgba(255,247,220,.7)';
     for(let i=bubbles.length-1;i>=0;i--){const b=bubbles[i];b.x-=n[0]*b.v*.016;b.y-=n[1]*b.v*.016;
      if(dot([b.x,b.y],n)<sl||b.y<0||b.y>.95||Math.abs(b.x)>.3){bubbles.splice(i,1);continue}
      const [X,Y]=P([b.x,b.y]);ctx.beginPath();ctx.arc(X,Y,b.r*H,0,7);ctx.fill()}}}
  }
  // lacing: foam left on the glass where the level went down
  if(front)for(const y of laces){ctx.fillStyle='rgba(255,252,240,.16)';
   for(let i=0;i<26;i++){const x=(((i*.618+y*7)%1)-.5)*R*.9,yy=y+Math.sin(i*2.9+y*50)*.012;const [X,Y]=P([x,yy]);ctx.beginPath();ctx.ellipse(X,Y,H*(.006+.006*((i*.37)%1)),H*.003,0,0,7);ctx.fill()}}
  if(front&&pourT>0){ctx.fillStyle=c1;const [X,Y]=P([0,0]);ctx.fillRect(X-3,Y-14,6,H*(1-vol)+14)}
  ctx.restore();
  // the solid base: thick glass with the beer seen through it
  g=ctx.createLinearGradient(0,base-H*.07,0,base);g.addColorStop(0,vol>.05?c2+'66':'rgba(255,255,255,.08)');g.addColorStop(1,'rgba(255,255,255,.2)');
  ctx.fillStyle=g;path([[-.405*R,.93],[.405*R,.93],[.4*R,1],[-.4*R,1]]);ctx.fill();
  ctx.save();ctx.translate(cx,base-H*.004);ctx.scale(1,.12);ctx.strokeStyle='rgba(255,255,255,.35)';ctx.lineWidth=7;ctx.beginPath();ctx.arc(0,0,H*.4*R,0,Math.PI);ctx.stroke();ctx.restore();
  // the logo, printed on the side and wrapped round the glass (seen only from the front)
  printLogo(o);
  // condensation on the cold outside
  if(vol>.05){const lvl=surface(vol+foam,0);
   for(const d of DROPS){if(d.y<lvl)continue;const hw=halfWidth(d.y),phi=Math.asin(d.u)+theta,c=Math.cos(phi);if(c<.15)continue;
    const X=cx+Math.sin(phi)*hw*H,Y=base-H+d.y*H,rr=d.r*H*(.6+.4*c);
    ctx.fillStyle=`rgba(255,255,255,${.1*d.a})`;ctx.beginPath();ctx.ellipse(X,Y,rr*c,rr,0,0,7);ctx.fill();
    ctx.strokeStyle=`rgba(0,0,0,${.18*d.a})`;ctx.lineWidth=.8;ctx.beginPath();ctx.ellipse(X,Y,rr*c,rr,0,.2,Math.PI-.2);ctx.stroke();
    ctx.fillStyle=`rgba(255,255,255,${.7*d.a})`;ctx.beginPath();ctx.arc(X-rr*.35,Y-rr*.35,Math.max(.6,rr*.28),0,7);ctx.fill()}}
  // walls: bright outer edge, darker inner edge, long highlights, the bulge catching light
  ctx.lineJoin='round';
  ctx.strokeStyle='rgba(255,255,255,.55)';ctx.lineWidth=1.6;path(OUT);ctx.stroke();
  ctx.save();ctx.translate(cx,0);ctx.scale(.965,1);ctx.translate(-cx,0);ctx.strokeStyle='rgba(0,0,0,.18)';ctx.lineWidth=1;path(GLASS);ctx.stroke();ctx.restore();
  const hl=(x0,x1,y0,y1,al)=>{g=ctx.createLinearGradient(0,base-H+y0*H,0,base-H+y1*H);g.addColorStop(0,'rgba(255,255,255,0)');g.addColorStop(.25,`rgba(255,255,255,${al})`);g.addColorStop(.8,`rgba(255,255,255,${al*.6})`);g.addColorStop(1,'rgba(255,255,255,0)');
   ctx.fillStyle=g;ctx.beginPath();ctx.moveTo(...P([x0*R,y0]));ctx.lineTo(...P([(x0+x1)*R,y0]));ctx.lineTo(...P([(x0+x1)*R*.86,y1]));ctx.lineTo(...P([x0*R*.86,y1]));ctx.closePath();ctx.fill()};
  hl(-.41,.06,.2,.9,.32);hl(-.3,.015,.22,.86,.18);hl(.33,.03,.22,.88,.14);
  g=ctx.createLinearGradient(0,base-H*.92,0,base-H*.8);g.addColorStop(0,'rgba(255,255,255,0)');g.addColorStop(.5,'rgba(255,255,255,.35)');g.addColorStop(1,'rgba(255,255,255,0)');
  ctx.fillStyle=g;path([[-.49*R,.08],[-.38*R,.08],[-.38*R,.19],[-.48*R,.19]]);ctx.fill();
  // the rim, seen slightly from above
  ctx.save();ctx.translate(cx,base-H);ctx.scale(1,.1);ctx.lineWidth=9;
  ctx.strokeStyle='rgba(255,255,255,.22)';ctx.beginPath();ctx.arc(0,0,.47*R*H,Math.PI,2*Math.PI);ctx.stroke();
  ctx.strokeStyle='rgba(255,255,255,.7)';ctx.beginPath();ctx.arc(0,0,.47*R*H,0,Math.PI);ctx.stroke();ctx.restore();
  ctx.restore();
 }

 /* the app logo as a print on the glass: cut into vertical slices and laid round the cylinder,
    squeezed and fading towards the edges, gone when that side faces away */
 function printLogo(o){
  const {cx,base,H,theta,alpha,id}=o,im=iconImg[id],y=.52,hw=halfWidth(y)*H,size=H*.2,span=.62,slices=18;
  const ok=im&&im.complete&&im.naturalWidth,Y=base-H+y*H-size/2;
  ctx.save();
  for(let s=0;s<slices;s++){const phi0=(s/slices*2-1)*span+theta,phi1=((s+1)/slices*2-1)*span+theta,c=Math.cos((phi0+phi1)/2);
   if(c<.12)continue;const x0=cx+Math.sin(phi0)*hw,x1=cx+Math.sin(phi1)*hw;if(x1<=x0)continue;
   ctx.globalAlpha=alpha*.86*Math.pow(c,.6);
   if(ok){const sw=im.naturalWidth/slices;ctx.drawImage(im,s*sw,0,sw,im.naturalHeight,x0,Y,x1-x0+.6,size)}
   else{ctx.fillStyle=(FALLBACK[id]||['#333'])[0];ctx.fillRect(x0,Y,x1-x0+.6,size)}}
  ctx.restore();
  if(!ok){const c=Math.cos(theta);if(c>.4){ctx.save();ctx.globalAlpha=alpha*c;ctx.fillStyle='#fff';ctx.font=`700 ${H*.09}px TLPHand,cursive`;ctx.textAlign='center';ctx.textBaseline='middle';ctx.fillText((FALLBACK[id]||['','·'])[1],cx+Math.sin(theta)*hw,base-H+y*H);ctx.restore()}}
  // the ink sits on the glass: a little shine across it
  const g=ctx.createLinearGradient(cx-hw,0,cx+hw,0);g.addColorStop(.3,'rgba(255,255,255,0)');g.addColorStop(.38,`rgba(255,255,255,${.18*alpha})`);g.addColorStop(.46,'rgba(255,255,255,0)');
  ctx.fillStyle=g;ctx.fillRect(cx-hw,Y,hw*2,size);
 }

 function frame(t){
  if(!pub.isConnected){removeEventListener('devicemotion',onMotion);return}
  const dt=Math.min(.05,(t-(last||t))/1000);last=t;
  const w=pub.clientWidth,h=pub.clientHeight,k=Math.min(2,devicePixelRatio||1);
  if(cv.width!==Math.round(w*k)||cv.height!==Math.round(h*k)){cv.width=Math.round(w*k);cv.height=Math.round(h*k)}
  ctx.setTransform(k,0,0,k,0,0);ctx.clearRect(0,0,w,h);
  // frosted pane over the window view (the page behind is blurred by CSS)
  ctx.fillStyle='rgba(214,224,230,.13)';ctx.fillRect(0,0,w,h);

  // the tray swivels to the nearest glass
  if(!dragging)pos+=(target-pos)*Math.min(1,dt*8);
  const front=mod(Math.round(pos));
  if(front!==cur){cur=front;fresh(false);label()}

  // the front beer: surface follows gravity with a little slosh; beyond the lip it pours out
  let diff=(tiltA==null?0:tiltA)-ang;diff=Math.atan2(Math.sin(diff),Math.cos(diff));
  vel+=(diff*34-vel*4.6)*dt;ang+=vel*dt;ang=Math.atan2(Math.sin(ang),Math.cos(ang));
  if(pourT>0){pourT-=dt;V=Math.min(.8,V+dt*.72);F=Math.min(.1,F+dt*.12)}
  else if(V>.03){if(F>.025)F=Math.max(.025,F-dt*.006)}else F=Math.max(0,F-dt*.05); // the head settles, never grows back by itself
  if(shake>3&&V>.05){F=Math.min(.2,F+dt*.05*shake);shake*=.8}
  const cap=capacity(ang);flow=0;
  if(V+F>cap+.001){const out=Math.min(V+F-cap,dt*(.18+1.2*(V+F-cap)));flow=out/dt;const fo=Math.min(F,out);F-=fo;V=Math.max(0,V-(out-fo))}
  if(pourT<=0&&V>.03){const top=surface(V+F,0);if(lastLace<0)lastLace=top;else if(top-lastLace>.08&&laces.length<8){laces.push(top-.006);lastLace=top}}
  if(Math.abs(ang)<.45)needUpright=false; // stand the glass up once before it can open anything again
  if(!done&&!emptying&&!needUpright&&pourT<=0&&V<.012&&F<.02){emptying=true;note.textContent='last orders';setTimeout(()=>{emptying=false;if(pub.isConnected&&!done)go()},500)}

  // lazy Susan: the front glass big and centred, the others round the back
  const floor=h-64,H0=Math.min(floor-96,w*1.1),cx=w/2,spread=w*.42;
  ctx.save();ctx.translate(cx,floor-h*.035);ctx.scale(1,.15);ctx.fillStyle='rgba(255,255,255,.05)';ctx.strokeStyle='rgba(255,255,255,.12)';ctx.lineWidth=6;
  ctx.beginPath();ctx.arc(0,0,w*.47,0,7);ctx.fill();ctx.stroke();ctx.restore();
  const order=services.map((s,i)=>{const th=(i-pos)*2*Math.PI/N;return{i,th,z:Math.cos(th)}}).sort((a,b)=>a.z-b.z);
  for(const gl of order){const z=(gl.z+1)/2,sc=.42+.58*z*z;
   drawGlass({cx:cx+Math.sin(gl.th)*spread,base:floor-(1-z)*h*.075,H:H0*sc,theta:gl.th,alpha:.4+.6*z,id:services[gl.i][0],front:gl.i===cur&&z>.97,a:ang})}
  // pouring over the lip: a stream falling with gravity, off the screen
  if(flow>.02){const lip=lowLip(ang),X=cx+lip[0]*H0,Y=floor-H0+lip[1]*H0,G=[Math.sin(ang),Math.cos(ang)],len=h*1.2;
   const [c1,,head]=BEER[services[cur][0]]||BEER.bandcamp;
   ctx.strokeStyle=F>.01?head:c1;ctx.lineCap='round';ctx.lineWidth=Math.min(14,2+flow*22);
   ctx.beginPath();ctx.moveTo(X,Y);ctx.quadraticCurveTo(X+G[0]*len*.25-G[1]*12,Y+G[1]*len*.25+G[0]*12,X+G[0]*len,Y+G[1]*len);ctx.stroke()}
  hint.textContent=motion?'drag to turn · tip to drink':'drag to turn';
  if(window.__tlpPubDebug)pub.dataset.state=[V.toFixed(3),F.toFixed(3),ang.toFixed(2),cur,pos.toFixed(2)].join(' ');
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
