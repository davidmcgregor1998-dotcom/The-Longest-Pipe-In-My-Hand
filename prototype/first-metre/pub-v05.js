/* Listening as a pint (after iBeer, Hottrix 2008; drawn fresh). A lazy Susan of drinks behind the
   frosted window, each in its own glass with the app's logo printed on it:
     Spotify    – cloudy German wheat beer (Erdinger-ish) in a tall weizen vase, huge head
     Bandcamp   – hipster IPA in a stemmed teku glass
     NTS        – stout in a tulip pint
     SoundCloud – hazy orange IPA in a nonic pint
     (and a glass of water, which opens nothing)
   Drag left/right to swivel the tray; it settles on the nearest glass. The front drink stays level
   with the world (the phone's own gravity, smoothed); tip it like a pint and it runs over the lip,
   faster the further you tip: you're drinking it. Empty glass = that app opens. Each glass fills on arrival. Tap an empty glass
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
/* Clip first, then sample the free surface in gravity coordinates. Keep its
   actual vertices for the meniscus and froth so the details ride the wave. */
function wavy(poly,n,d,amp,t){
 const out=[],tg=[n[1],-n[0]];
 out.edge=[];
 for(let i=0;i<poly.length;i++){
  const a=poly[i],b=poly[(i+1)%poly.length];
  out.push(a);
  if(Math.abs(dot(a,n)-d)>1e-7||Math.abs(dot(b,n)-d)>1e-7)continue;
  const width=Math.hypot(b[0]-a[0],b[1]-a[1]);
  if(width<.001)continue;
  const count=Math.ceil(width*125);
  for(let k=0;k<=count;k++){
   const f=k/count,x=a[0]+(b[0]-a[0])*f,y=a[1]+(b[1]-a[1])*f;
   const u=dot([x,y],tg),e=Math.sin(Math.PI*f);
   const wave=amp*(Math.sin(u*29+t*8.1)+.4*Math.sin(u*51-t*12.3));
   const off=e*(wave-.011*width+.0012*Math.sin(u*87)+.0006*Math.cos(u*176));
   const point=[x-n[0]*off,y-n[1]*off];
   out.edge.push(point);
   if(k&&k<count)out.push(point);
  }
 }
 return out;
}
const rand=s=>()=>(s=(s*16807)%2147483647)/2147483647;
/* Reflections follow the actual silhouette. Bake the different thicknesses of
   glass and the condensed water once per shape instead of shading every frame. */
function optics(G,scale){
 const W=Math.max(...G.right.map(p=>p[0])),h=G.bottom;
 const layer=document.createElement('canvas');
 layer.width=Math.ceil(2*scale*W);layer.height=Math.ceil(scale*h);
 const c=layer.getContext('2d'),rnd=rand(511+layer.width);
 c.scale(layer.width/(2*W),layer.height/h);c.translate(W,0);
 const band=(a,b,col,top=0,end=h)=>{
  const ys=[top,...G.right.map(p=>p[1]).filter(y=>y>top&&y<end),end];
  c.fillStyle=col;c.beginPath();
  for(const y of ys)c.lineTo(halfWidth(G,y)*a,y);
  for(const y of ys.reverse())c.lineTo(halfWidth(G,y)*b,y);
  c.closePath();c.fill();
 };
 const fade=(a,b,stops)=>{
  const g=c.createLinearGradient(0,a,0,b);
  for(const [v,col] of stops)g.addColorStop(v,col);
  return g;
 };
 for(const side of [-1,1]){
  const edge=(a,b,col)=>band(side*a,side*b,col);
  edge(.988,1,'#ffffffae');edge(.966,.989,'#19202c99');
  edge(.946,.967,'#ffffefa0');edge(.90,.945,'#21160964');
  edge(.879,.90,'#fff1c836');edge(.84,.878,'#4630213a');
  for(let i=0;i<18;i++)edge(.43+i*.023,.456+i*.023,'rgba(34,17,7,'+(.014+.19*(i/17)**2)+')');
 }
 // A cold window on one side, a much warmer light on the other.
 band(-.865,-.72,fade(0,h,[[0,'#fff0'],[.09,'#effaff86'],[.17,'#f6ffff54'],[.28,'#fdffff08'],[.39,'#ffffff34'],[.83,'#cadffb20'],[1,'#fff0']]));
 band(-.735,-.72,'#ffffffe0',.074*h,.201*h);
 band(-.67,-.64,fade(0,h,[[0,'#fff0'],[.12,'#ffffff6a'],[.58,'#fff1'],[1,'#fff0']]));
 band(-.62,-.60,'#fffffb2e',.24*h,.86*h);
 band(.59,.77,fade(0,h,[[0,'#fff0'],[.2,'#fff8dc1a'],[.44,'#fff0'],[.77,'#ffe9aa36'],[1,'#fff0']]));
 band(.813,.842,'#fff6e269',.13*h,.73*h);
 band(.797,.804,'#ffffffb2',.19*h,.69*h);
 for(let i=0;i<1250;i++){
  const y=(.024+.95*rnd())*h,u=(rnd()-.5)*1.9,x=u*halfWidth(G,y);
  const r=(.0007+.0062*rnd()**6)*(1-.45*Math.abs(u));
  if(i>480&&Math.abs(u)<.56)continue;
  c.save();c.translate(x,y);c.scale(r,r*(1+rnd()*.36));
  const g=c.createLinearGradient(0,-1,0,1);
  g.addColorStop(0,'#1408008a');g.addColorStop(.48,'#2c18042f');g.addColorStop(.84,'#fff4c680');g.addColorStop(1,'#fff9e521');
  c.fillStyle=g;c.beginPath();c.arc(0,0,1,0,7);c.fill();
  c.fillStyle='#fffafaef';c.beginPath();c.arc(-.34,-.5,.24,0,7);c.fill();c.restore();
 }
 return {W,layer};
}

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

 let pos=0,target=0,cur=0,V=0,F=0,ang=0,vel=0,pourT=0,flow=0,done=false,emptying=0,needUpright=false,last=0,motion=false,shake=0,fdt=.016,time=0;
 const laces=[];let lastLace=-1;
 const bubbles=[],drops=[];
 const mod=i=>((i%N)+N)%N;
 const D=()=>DRINK[services[cur][0]]||DRINK.soundcloud;
 // A serving belongs to a glass. Only the stationary front slot receives input.
 const servings=services.map(()=>null),fillTime=1.72;
 let settled=false,arrival=0,ripple=0,refill=0,impact=0;
 function resetMotion(){
  ang=vel=flow=shake=ripple=impact=0;drops.length=bubbles.length=0;emptying=0;
 }
 function fresh(){
  resetMotion();V=F=0;pourT=fillTime;done=false;refill=0;needUpright=true;
  laces.length=0;lastLace=-1;note.textContent='';
 }
 function select(index){
  servings[cur]={vol:V,foam:F,remaining:pourT,laces:laces.slice(),lastLace};
  cur=index;listening++;calmTo=0;note.style.opacity='1';fresh();label();
  const saved=servings[cur];
  if(saved&&(saved.vol>.012||saved.remaining>0)){
   V=saved.vol;F=saved.foam;pourT=saved.remaining;
   laces.push(...saved.laces);lastLace=saved.lastLace;
  }
 }
 function label(){const [id,name]=services[cur];open.style.visibility=id==='water'?'hidden':'visible';open.setAttribute('aria-label','Open '+name+' now');pub.setAttribute('aria-label',name+': drag to turn, tip to drink')}
 function go(){if(calmTo||refill>0)return;const [id,name]=services[cur];done=true;needUpright=true;
  if(id==='water'){listen();return}
  if(window.TLPCapabilities?.musicServices?.includes(id)&&dispatch('openMusicService',{service:id})){note.textContent='';refill=1.6;return}
  note.textContent=name+' opens on the phone'}
 /* the glass of water: a minute of listening, written into the fog a line at a time
    (original prompts after Pauline Oliveros's Deep Listening; her own texts aren't reproduced) */
 const LISTEN=['put the phone down','listen for the furthest sound you can hear','now the nearest one: your breath counts',
  'find a sound that was there all along','let every sound be the same size','when one stops, listen to what is left','after Pauline Oliveros'];
 let listening=0,calm=0,calmTo=0; // calm: the glasses fade away while the listening text is up
 function listen(){const run=++listening;let i=0;calmTo=1;note.style.transition='opacity 1.6s';
  const step=()=>{if(run!==listening||!pub.isConnected)return;if(i>=LISTEN.length){note.style.opacity='0';setTimeout(()=>{if(run===listening){note.textContent='';note.style.opacity='1';calmTo=0;fresh()}},1800);return}
   note.style.opacity='0';setTimeout(()=>{if(run!==listening)return;note.textContent=LISTEN[i];note.style.opacity=i===LISTEN.length-1?'.6':'1';i++;setTimeout(step,i===LISTEN.length?4000:9000)},900)};
  step()}
 open.onclick=go;label();fresh();

 // drag = swivel the tray; tap an empty glass = pour; double tap = open now
 let down=null,lastTap=0,dragging=false,vx=0,lx=0,lt=0;
 pub.addEventListener('pointerdown',e=>{if(e.target.closest('button'))return;down={x:e.clientX,y:e.clientY,t:performance.now(),p:pos};dragging=false;vx=0;lx=e.clientX;lt=performance.now();try{pub.setPointerCapture(e.pointerId)}catch(_){}});
 pub.addEventListener('pointermove',e=>{if(!down)return;const dx=e.clientX-down.x;if(!dragging&&Math.abs(dx)>10)dragging=true;
  if(dragging){lastTap=0;pos=down.p-dx/(pub.clientWidth*.55);const now=performance.now();vx=(e.clientX-lx)/Math.max(1,now-lt);lx=e.clientX;lt=now}});
 pub.addEventListener('pointerup',e=>{if(!down)return;const d=down;down=null;
  if(dragging){dragging=false;target=Math.round(pos-vx*.35);return}
  const now=performance.now();if(Math.abs(e.clientX-d.x)<12&&Math.abs(e.clientY-d.y)<12&&now-d.t<350){
   if(lastTap&&now-lastTap<330){lastTap=0;go();return}lastTap=now;
   setTimeout(()=>{if(lastTap===now&&settled&&!calmTo&&V+F<.35&&pourT<=0)fresh()},340)}});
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
 let ctx=cv.getContext('2d');
 const malt=new Image();malt.src='assets/ale-macro.webp';
 const layers=new Map(),tray=document.createElement('canvas');
 let trayKey='';

 function froth(edge,wet,head,H,P){
  const seed=rand(wet?825:671);
  ctx.save();
  if(wet){
   ctx.beginPath();for(const p of edge)ctx.lineTo(...P(p));
   ctx.lineWidth=.003*H;ctx.strokeStyle='#ffedc982';ctx.stroke();
  }
  for(let i=1;i<edge.length;i++){
   const p=edge[i-1],q=edge[i];
   const density=wet?5:4;
   for(let k=0;k<density;k++){
    const u=seed(),r=H*(.00065+seed()**3*(wet?.0027:.003));
    const [x,y]=P([p[0]+(q[0]-p[0])*u,p[1]+(q[1]-p[1])*u]);
    const yy=y+H*(seed()-.5)*(wet?.012:.003);
    ctx.beginPath();ctx.arc(x,yy,r,0,7);
    ctx.fillStyle=wet?(k%2?'#fff8df91':'#ffebb8c7'):head;ctx.fill();
   }
  }
  ctx.restore();
 }

 function drawGlass(o){
  const {cx,base,H,theta,alpha,id,front}=o,d=DRINK[id]||DRINK.soundcloud,G=GLASSES[d.glass],[c1,c2,head]=d.c;
  const vol=o.serving?.vol||0,foam=o.serving?.foam||0,a=o.a,amp=front?Math.min(.024,ripple+Math.abs(vel)*.003+flow*.006):0;
  const P=p=>[cx+p[0]*H,base-H+p[1]*H];
  const path=poly=>{ctx.beginPath();poly.map(P).forEach((p,i)=>i?ctx.lineTo(...p):ctx.moveTo(...p));ctx.closePath()};
  const wr=G.right[0][0]*2,bw=G.right[G.right.length-1][0];
  ctx.save();ctx.globalAlpha=alpha;
  // shadow on the tray
  let g=ctx.createRadialGradient(cx,base,0,cx,base,H*.24);g.addColorStop(0,'rgba(0,0,0,.32)');g.addColorStop(1,'rgba(0,0,0,0)');
  ctx.save();ctx.translate(cx,base);ctx.scale(1,.16);ctx.translate(-cx,-base);ctx.fillStyle=g;ctx.beginPath();ctx.arc(cx,base,H*.24,0,7);ctx.fill();ctx.restore();
  // stem and foot (stemmed glasses)
  if(G.stem){const [y0,y1,sw]=G.stem;g=ctx.createLinearGradient(cx-sw*H,0,cx+sw*H,0);[[0,'#fff9'],[.13,'#182321ae'],[.25,'#fff'],[.44,'#d7ebfa55'],[.75,'#131821ab'],[.88,'#fff9'],[1,'#fffa']].forEach(v=>g.addColorStop(...v));
   ctx.fillStyle=g;path([[-sw,y0],[sw,y0],[sw*1.1,y1],[-sw*1.1,y1]]);ctx.fill();
   ctx.save();ctx.translate(cx,base-H*.02);ctx.scale(1,.16);g=ctx.createRadialGradient(0,0,0,0,0,G.foot*H);g.addColorStop(0,'rgba(255,255,255,.16)');g.addColorStop(1,'rgba(255,255,255,.05)');
   ctx.fillStyle=g;ctx.beginPath();ctx.arc(0,0,G.foot*H,0,7);ctx.fill();ctx.strokeStyle='rgba(255,255,255,.5)';ctx.lineWidth=7;ctx.stroke();ctx.restore()}
  path(G.out);ctx.fillStyle='rgba(235,242,246,.07)';ctx.fill();
  // the drink
  const n=gdir(a),tg=[n[1],-n[0]];ctx.save();path(G.inner);ctx.clip();
  if(vol+foam>.002){
   const sf=surface(G,vol+foam,a),sl=surface(G,vol,a);
   const photo=malt.complete&&malt.naturalWidth>0;
   const bp=wavy(below(G.inner,n,sl),n,sl,amp,time);
   if(foam>.0005){
    const fp=wavy(below(G.inner,n,sf),n,sf,amp*.7,time);
    ctx.save();path(fp);ctx.clip();
    ctx.fillStyle=head;ctx.fillRect(cx-H,base-H,2*H,H);
    ctx.translate(cx,base-H);ctx.rotate(-a);
    const depth=(sl-sf)*H;
    // Texture in gravity coordinates. Center its pores on the actual head,
    // even when the visible section has migrated to the side of the glass.
    const ends=fp.edge.map(p=>dot(p,tg));
    const mid=ends.length?(Math.min(...ends)+Math.max(...ends))*.5:0;
    const span=Math.max(wr*1.25,depth/H*3.2,.63);
    if(photo){
     ctx.globalAlpha=alpha*(id==='nts'?.46:.58);
     const tile=span*H,ht=tile*.42;
     const x=(mid-span/2)*H,y=sl*H-ht;
     for(let i=-1;i<=1;i++){
      if(i!==0&&Math.abs(a)<.25)continue;
      ctx.drawImage(malt,0,0,1254,540,x+i*tile,y,tile,ht);
     }
     ctx.globalAlpha=alpha;
    }
    // Scatter light in the crown, absorb it near the wet underside.
    g=ctx.createLinearGradient(0,sf*H,0,sl*H);
    g.addColorStop(0,'#fffef8bf');g.addColorStop(.24,'#fffef531');g.addColorStop(.68,'#fff9ee0d');
    g.addColorStop(.94,'#aa692324');g.addColorStop(1,'#79390066');
    ctx.fillStyle=g;ctx.fillRect(-H,-H,H*2,H*3);
    ctx.restore();
    froth(fp.edge,false,head,H,P);
   }
   if(vol>.0001){
    ctx.save();path(bp);ctx.clip();
    g=ctx.createLinearGradient(0,base-H,0,base-H*(1-G.bottom));
    g.addColorStop(0,c1);g.addColorStop(1,c2);
    ctx.fillStyle=g;ctx.fillRect(cx-H,base-H,2*H,H);
    if(!d.water){
     if(photo){
      const width=Math.max(...G.right.map(p=>p[0]))*H*2;
      ctx.globalAlpha=alpha*(id==='nts'?.027:d.haze>.2?.68:.48);
      // Keep the backlight fixed to the glass as the surface moves.
      const height=G.bottom*H*.61;
      ctx.drawImage(malt,0,655,1254,599,cx-width/2,base-H+G.bottom*H-height,width,height);
      ctx.scale(1,-1);
      ctx.drawImage(malt,0,655,1254,599,cx-width/2,H-base-G.bottom*H+height,width,height);
      ctx.scale(1,-1);
      ctx.globalAlpha=alpha;
     }
     const heat=ctx.createRadialGradient(cx-H*.023,base-H*.27,0,cx,base-H*.32,H*.41);
     heat.addColorStop(0,id==='nts'?'#68180245':'#ffe27768');heat.addColorStop(.57,'#cb680300');
     heat.addColorStop(1,id==='nts'?'#0501018f':'#7c2a0052');
     ctx.fillStyle=heat;ctx.fillRect(cx-H,base-H,2*H,H);
     if(d.haze){ctx.fillStyle='rgba(255,237,192,'+d.haze*.47+')';ctx.fillRect(cx-H,base-H,2*H,H)}
    }
    ctx.translate(cx,base-H);ctx.rotate(-a);
    g=ctx.createLinearGradient(0,sl*H,0,(sl+.055)*H);
    g.addColorStop(0,d.water?'#f5ffffbb':'#55220072');g.addColorStop(.24,d.water?'#acdcf193':'#9b4a0016');g.addColorStop(1,'#0000');
    ctx.fillStyle=g;ctx.fillRect(-H,-H,2*H,3*H);
    ctx.restore();
    if(foam>.002)froth(bp.edge,true,head,H,P);
    // bubbles rise against gravity and pop with a small fading ring at the top
    ctx.save();path(bp);ctx.clip();
    if(front&&!d.water){if(bubbles.length<(d.haze>.2?58:90)&&Math.random()<fdt*36){const s=[-.3,.1,.35][(Math.random()*3)|0]*bw;bubbles.push({x:Math.random()<.7?s+(Math.random()-.5)*.004:(Math.random()-.5)*bw*1.6,y:G.bottom-.01,v:.12+Math.random()*.18,r:.00075+Math.random()**2*.0018,pop:0})}
     for(let i=bubbles.length-1;i>=0;i--){const b=bubbles[i];
      if(b.pop>0){b.pop+=fdt*5;if(b.pop>=1){bubbles.splice(i,1);continue}const [X,Y]=P([b.x,b.y]);
       ctx.strokeStyle=`rgba(255,250,230,${(1-b.pop)*.5})`;ctx.lineWidth=.7;ctx.beginPath();ctx.arc(X,Y,b.r*H*(1+b.pop*1.8),0,7);ctx.stroke();continue}
      b.x-=n[0]*b.v*fdt;b.y-=n[1]*b.v*fdt;
      if(Math.abs(b.x)>halfWidth(G,b.y)){bubbles.splice(i,1);continue}
      if(dot([b.x,b.y],n)<sl+.002){b.pop=.001;const q=dot([b.x,b.y],n)-sl;b.x-=n[0]*q;b.y-=n[1]*q;continue}
      if(b.y<0||b.y>G.bottom+.01){bubbles.splice(i,1);continue}
      const [X,Y]=P([b.x,b.y]);ctx.fillStyle=id==='nts'?'rgba(230,200,160,.22)':'rgba(255,247,220,.7)';ctx.beginPath();ctx.arc(X,Y,b.r*H,0,7);ctx.fill()}}ctx.restore()}
  }
  if(front&&!d.water)for(const y of laces){ctx.fillStyle='rgba(255,252,240,.11)';
   for(let i=0;i<26;i++){const x=(((i*.618+y*7)%1)-.5)*wr*.9,yy=y+Math.sin(i*2.9+y*50)*.012;const [X,Y]=P([x,yy]);ctx.beginPath();ctx.ellipse(X,Y,H*(.006+.006*((i*.37)%1)),H*.003,0,0,7);ctx.fill()}}
  ctx.restore();
  if(!G.stem){
   const X=bw*H,Y=base-H*(1-G.bottom),b=base-Y;
   g=ctx.createLinearGradient(0,Y,0,base);
   [[0,vol>.05&&!d.water?c2:'#ecf4ff55'],[.13,'#3c2311a1'],[.23,'#fffce272'],[.48,'#afb7ae2a'],[.76,'#090b0e61'],[.91,'#fffef8b9'],[1,'#252225b0']].forEach(v=>g.addColorStop(...v));
   ctx.fillStyle=g;path([[-bw,G.bottom],[bw,G.bottom],[bw*.985,1],[-bw*.985,1]]);ctx.fill();
   const glint=rand(73);
   for(let i=0;i<30;i++){
    const x=cx+X*(glint()-.5)*1.94;
    ctx.fillStyle=i%2?'#ffffff25':'#14192317';
    ctx.fillRect(x,Y+b*.17,X*.055*glint(),b*.68);
   }
   ctx.beginPath();ctx.ellipse(cx,Y,X,b*.19,0,0,Math.PI);
   ctx.fillStyle=vol>.05&&!d.water?c2+'ad':'#15141040';ctx.fill();
   ctx.lineWidth=H*.003;ctx.strokeStyle='#1e151169';ctx.stroke();
   for(const s of [-1,1]){
    g=ctx.createLinearGradient(cx+s*X,0,cx+s*.5*X,0);
    [[0,'#fff'],[.11,'#282021c2'],[.19,'#fff8'],[.3,'#0005'],[.56,'#fafbff69'],[1,'#fff0']].forEach(v=>g.addColorStop(...v));
    ctx.fillStyle=g;ctx.fillRect(cx+s*X*.5,Y,s*X*.5,b);
   }
   ctx.lineWidth=1.2;ctx.strokeStyle='#fff9';ctx.beginPath();ctx.ellipse(cx,base-1,X*.99,H*.006,0,0,Math.PI);ctx.stroke();
  }
  if(id!=='water')printLogo(o,G);
  if(!layers.has(G))layers.set(G,optics(G,800));
  const {W,layer}=layers.get(G);
  ctx.drawImage(layer,cx-W*H,base-H,W*H*2,G.bottom*H);
  const rw=G.right[0][0]*H,top=base-H;
  g=ctx.createLinearGradient(cx-rw,0,cx+rw,0);
  [[0,'#fff'],[.14,'#ccd3e595'],[.25,'#fff'],[.38,'#c1bec074'],[.75,'#fff9'],[.94,'#fff'],[1,'#9399a7']].forEach(v=>g.addColorStop(...v));
  for(const s of [-1,1]){
   ctx.lineWidth=H*.006;ctx.strokeStyle='#0e0e0f69';ctx.beginPath();
   ctx.ellipse(cx,top+1,rw,rw*.081,0,s===1?0:Math.PI,s===1?Math.PI:Math.PI*2);ctx.stroke();
   ctx.strokeStyle=g;ctx.lineWidth=H*(s===1?.004:.002);
   ctx.beginPath();ctx.ellipse(cx,top,rw,rw*.081,0,s===1?0:Math.PI,s===1?Math.PI:Math.PI*2);ctx.stroke();
  }
  if(front&&pourT>0&&impact>0)fillJet(cx,top,H,G,d,vol,foam);
  ctx.restore();
 }

 function fillJet(cx,top,H,G,d,vol,foam){
  const x=cx-H*(G.stem?.009:.029),y=top+H*surface(G,vol+foam,0),w=H*.026*Math.sqrt(impact);
  ctx.save();ctx.globalAlpha*=Math.min(1,impact*3);
  const g=ctx.createLinearGradient(x-w,0,x+w,0);
  [[0,'#fff9'],[.15,d.c[1]],[.34,d.c[0]],[.53,d.water?'#f0faff8f':'#fff6bd96'],[.62,d.c[0]],[.86,d.c[1]],[1,'#fffa']].forEach(v=>g.addColorStop(...v));
  ctx.fillStyle=g;ctx.beginPath();
  for(const side of [-1,1])for(let i=0;i<=26;i++){
   const t=side<0?i/26:1-i/26;
   ctx.lineTo(x+w*(side*(.99-.33*t)+.058*Math.sin(t*27-time*34)+.08*Math.sin(t*12-time*16)),y*t);
  }
  ctx.closePath();ctx.fill();
  if(!d.water){
   const mist=ctx.createRadialGradient(x,y,0,x,y,H*.072);
   mist.addColorStop(0,'#fffdf6e5');mist.addColorStop(1,'#ffecb600');
   ctx.fillStyle=mist;ctx.fillRect(x-H*.08,y-H*.026,H*.16,Math.min(H*.092,top+H*G.bottom-y));
  }
  const rnd=rand(256);
  for(let i=0;i<46;i++){
   const t=(time*(2.7+rnd())+rnd())%1,xx=x+(rnd()-.5)*H*.15*t,yy=y-H*(.01+.044*rnd())*t*(1-t)*4;
   ctx.fillStyle=i%2?'#fffbe0ad':d.c[2];ctx.beginPath();ctx.arc(xx,yy,H*(.0006+rnd()*.003),0,7);ctx.fill();
  }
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
 function drawPour(lipX,lipY,H,dir,G2,rate,d){
  const col=d.c[0];
  const w0=Math.min(H*.09,2+Math.sqrt(rate)*H*.07),sp=40+Math.sqrt(rate)*260,gr=900;
  const pts=[];for(let k=0;k<=24;k++){const s=k*.03;pts.push([lipX+dir[0]*sp*s+G2[0]*.5*gr*s*s,lipY+dir[1]*sp*s+G2[1]*.5*gr*s*s])}
  const side=sgn=>pts.map((p,k)=>{const q=pts[Math.min(k+1,pts.length-1)],r0=pts[Math.max(k-1,0)],dx=q[0]-r0[0],dy=q[1]-r0[1],l=Math.hypot(dx,dy)||1;
   const wk=w0*(1-k/pts.length*.65)*(1+.12*Math.sin(time*23+k*.9))/2;return[p[0]-dy/l*wk*sgn,p[1]+dx/l*wk*sgn]});
  ctx.save();
  function ribbon(left,right,fill){
   ctx.fillStyle=fill;ctx.beginPath();
   for(const p of side(left))ctx.lineTo(...p);
   for(const p of side(right).reverse())ctx.lineTo(...p);
   ctx.closePath();ctx.fill();
  }
  ribbon(-1,1,col);
  ribbon(-.95,-.58,d.c[1]);
  ribbon(-.62,-.54,'#fffbd694');
  ribbon(.17,.54,'#fffeef54');
  ribbon(.72,.89,'#fffce3ba');
  if(F>.005&&!d.water){
   ribbon(.66,1,d.c[2]);
   const rnd=rand(434);
   for(let i=0;i<85;i++){
    const u=(rnd()+time*1.9)%1,s=u*.36;
    const X=lipX+dir[0]*sp*s+G2[0]*.5*gr*s*s;
    const Y=lipY+dir[1]*sp*s+G2[1]*.5*gr*s*s;
    const dy=w0*(rnd()-.35)*(.65-u*.2);
    ctx.fillStyle='#fff8db9a';ctx.beginPath();
    ctx.arc(X-dir[1]*dy,Y+dir[0]*dy,rnd()*w0*.066,0,7);ctx.fill();
   }
  }
  ctx.restore();
  if(Math.random()<.5+rate){const e=pts[pts.length-1];drops.push({x:e[0],y:e[1],vx:dir[0]*sp*.5+(Math.random()-.5)*50,vy:dir[1]*sp*.5,r:w0*(.18+Math.random()*.22),c:col})}
 }

 function frame(t){
  // room closed: take the pint away (stops drawing and the motion sensor, and gives the pipe back)
  const room=pub.closest('#room');if(room&&room.hidden){listening++;pub.remove()}
  if(!pub.isConnected){removeEventListener('devicemotion',onMotion);return}
  const dt=Math.min(.05,Math.max(0,(t-(last||t))/1000));last=t;fdt=dt;time+=dt;
  const w=pub.clientWidth,h=pub.clientHeight,k=Math.min(2,devicePixelRatio||1);
  if(cv.width!==Math.round(w*k)||cv.height!==Math.round(h*k)){cv.width=Math.round(w*k);cv.height=Math.round(h*k)}
  ctx.setTransform(k,0,0,k,0,0);ctx.clearRect(0,0,w,h);
  ctx.fillStyle='rgba(214,224,230,.13)';ctx.fillRect(0,0,w,h); // frosted pane (the view behind is blurred by CSS)

  calm+=(calmTo-calm)*Math.min(1,dt*1.4);const show=1-calm;foot.style.opacity=String(1-calm*.85);
  if(!dragging){
   pos+=(target-pos)*(1-Math.exp(-10*dt));
   if(Math.abs(pos-target)<.008)pos=target;
  }
  const front=mod(Math.round(pos));
  if(front!==cur){select(front);arrival=0}
  const centered=!dragging&&pos===target;
  if(!centered){
   if(settled){resetMotion();if(!done)note.textContent=''}
   arrival=0;
  }
  else arrival+=dt;
  settled=centered&&arrival>=.09;
  const d=D(),G=GLASSES[d.glass];
  flow=0;
  if(settled&&!calmTo){
   if(refill>0&&(refill-=dt)<=0)fresh();
   if(pourT>0){
    // A steady jet, cut off before the foamy crown settles. A switch pauses the fill.
    pourT=Math.max(0,pourT-dt);
    const u=1-pourT/fillTime;
    V=d.vol*Math.min(1,u/.94);
    F=d.head*Math.pow(u,1.32);
    impact=Math.min(1,u*9,(1-u)*9);
    ripple=.012*impact;
    if(!pourT)needUpright=Math.abs(tiltA||0)>.85;
    shake=0;
   }else{
    const aim=tiltA||0;
    if(Math.abs(aim)<.65)needUpright=false;
    // Damped free surface with a faster, independently decaying capillary wave.
    let diff=(needUpright?0:aim)-ang;
    diff=Math.atan2(Math.sin(diff),Math.cos(diff));
    const accel=diff*82-vel*11;
    vel+=accel*dt;ang+=vel*dt;ang=Math.atan2(Math.sin(ang),Math.cos(ang));
    ripple=Math.min(.022,ripple*Math.exp(-4.6*dt)+Math.abs(accel)*dt*.004);
    if(V>.03){if(F>d.head*.35)F=Math.max(d.head*.35,F-dt*.004)}else F=Math.max(0,F-dt*.05);
    if(shake>3&&V>.05&&!d.water)F=Math.min(1-V,d.head+.15,F+dt*.05*shake);
    shake*=Math.exp(-10*dt);
    const cap=capacity(G,ang);
    if(V+F>cap+.0005&&dt>0){
     const ex=V+F-cap,rate=6*Math.pow(ex,1.5)+.6*ex+.03,out=Math.min(ex,rate*dt);
     flow=out/dt;
     const fo=Math.max(out-V,Math.min(F,out*Math.min(1,1.6*F/(V+F))));
     F=Math.max(0,F-fo);V=Math.max(0,V-(out-fo));
    }
    if(V>.03&&!d.water){
     const top=surface(G,V+F,0);
     if(lastLace<0)lastLace=top;
     else if(top-lastLace>.08&&laces.length<8){laces.push(top-.006);lastLace=top}
    }
    if(!done&&!needUpright&&V<.012&&F<.02){
     emptying+=dt;note.textContent=d.water?'':'last orders';
     if(emptying>=.5)go();
    }else emptying=0;
   }
  }
  // lazy Susan: the front glass big and centred, the others round the back
  const floorY=h-64,H0=Math.min(floorY-96,w*1.25),cx=w/2,spread=w*.42;
  ctx.save();ctx.globalAlpha=show;ctx.translate(cx,floorY-h*.035);ctx.scale(1,.15);ctx.fillStyle='rgba(255,255,255,.05)';ctx.strokeStyle='rgba(255,255,255,.12)';ctx.lineWidth=6;
  ctx.beginPath();ctx.arc(0,0,w*.47,0,7);ctx.fill();ctx.stroke();ctx.restore();
  const order=services.map((s,i)=>{const th=(i-pos)*2*Math.PI/N;return{i,th,z:Math.cos(th)}}).sort((a,b)=>a.z-b.z);
  const draw=gl=>{const z=(gl.z+1)/2,sc=.42+.58*z*z;
   drawGlass({cx:cx+Math.sin(gl.th)*spread,base:floorY-(1-z)*h*.075,H:H0*sc,theta:gl.th,alpha:(.4+.6*z)*show,id:services[gl.i][0],front:gl.i===cur&&settled,a:gl.i===cur&&settled?ang:0,serving:gl.i===cur?{vol:V,foam:F}:servings[gl.i]})}
  // The back glasses stay level. They cost one composite per frame until
  // the tray, viewport or a late-loading texture/icon changes.
  if(settled&&calm<.001&&w&&h){
   const key=[pos,cv.width,cv.height,k,malt.naturalWidth,...services.map(([id])=>iconImg[id]?.naturalWidth)].join('/');
   if(trayKey!==key){
    tray.width=cv.width;tray.height=cv.height;
    const screen=ctx;
    ctx=tray.getContext('2d');ctx.setTransform(k,0,0,k,0,0);
    for(const gl of order)if(gl.i!==cur)draw(gl);
    ctx=screen;trayKey=key;
   }
   ctx.drawImage(tray,0,0,w,h);
   draw(order[order.length-1]);
  }else{
   trayKey='';
   for(const gl of order)draw(gl);
  }
  // the pour, then the drops it sheds
  ctx.save();ctx.globalAlpha=show;
  if(settled&&flow>.01){const lip=lowLip(G,ang),X=cx+lip[0]*H0,Y=floorY-H0+lip[1]*H0,G2=[Math.sin(ang),Math.cos(ang)];
   const side=lip[0]>0?1:-1,dir=[side*.7+G2[0]*.5,G2[1]*.5],l=Math.hypot(dir[0],dir[1])||1;
   drawPour(X,Y,H0,[dir[0]/l,dir[1]/l],G2,flow,d)}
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
