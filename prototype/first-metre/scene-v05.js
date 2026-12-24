/* Window scene: a depth-layered landscape seen through wet glass (WebGL2).
   - Four layers (sky, far, mid, near) shift by depth with tilt, eased every frame.
   - Glass: milky condensation, still droplets that show the view inverted, and drops that slide
     down (towards real "down" as the phone tilts), clearing trails through the fog.
   - Light follows the clock: dawn, day, dusk, night; changes only on unlock or after 15 minutes.
   - Falls back to the existing CSS landscape if WebGL2 is unavailable or the context is lost.
   - Reduced motion: no parallax and no sliding drops. Pauses whenever the page is hidden. */
(function(){
'use strict';
const LAYERS=['sky','far','mid','near'],DEPTH=[.12,.32,.58,1];
const FOG={dawn:.5,day:.44,dusk:.37,night:.33};
/* Daylight: real photographs (Shlumble, CC0, see WINDOW_V05.md), advanced once per unlock.
   Dusk and night: the generated scenes, whose lights read as real bokeh. */
const PHOTOS=[{src:'window-0.webp',centre:[.20,.50],title:'Mottistone Common — Shlumble (CC0)'},
 {src:'window-1.webp',centre:[.395,.447],title:'Field at Newtown — Shlumble (CC0)'},
 {src:'window-2.webp',centre:[.566,.526],title:'Looking down Skinners Hill — Shlumble (CC0)'}];
const KEY='tlp.window.scene.v1';
const GRADE={dawn:[1.04,.97,.98,.015],day:[1,1,1,0]};
const usesPhoto=p=>p==='dawn'||p==='day';
const phaseOf=h=>h>=5&&h<8?'dawn':h>=8&&h<16?'day':h>=16&&h<19?'dusk':'night';
const VS=`#version 300 es
in vec2 aPos;out vec2 vUv;void main(){vUv=aPos*.5+.5;gl_Position=vec4(aPos,0.,1.);}`;
const FS=`#version 300 es
precision highp float;
uniform sampler2D uL0,uL1,uL2,uL3;
uniform vec2 uRes,uCover,uGrav,uCenter;uniform vec2 uOff[4];uniform float uTime,uFog,uMove;uniform vec4 uGrade;
in vec2 vUv;out vec4 outColor;
float h12(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}
vec2 h22(vec2 p){return fract(sin(vec2(dot(p,vec2(127.1,311.7)),dot(p,vec2(269.5,183.3))))*43758.5453);}
vec4 tap(sampler2D s,vec2 uv,float lod){return textureLod(s,clamp(uv,.001,.999),lod);}
vec3 view(vec2 uv,float lod){
 vec2 b=uCenter+(uv-.5)*uCover/1.3;
 vec3 c=tap(uL0,b+uOff[0],lod).rgb;vec4 l;
 l=tap(uL1,b+uOff[1],lod);c=c*(1.-l.a)+l.rgb;
 l=tap(uL2,b+uOff[2],lod);c=c*(1.-l.a)+l.rgb;
 l=tap(uL3,b+uOff[3],lod);c=c*(1.-l.a)+l.rgb;
 return c*uGrade.rgb+uGrade.a;}
/* still droplets: one per cell at most; returns (normal.xy, mask) */
vec3 still(vec2 p,float cell,float fill){
 vec2 id=floor(p/cell),f=fract(p/cell)-.5,h=h22(id);
 float r=mix(.13,.36,h.x*h.x);vec2 c=(h-.5)*(1.-2.*r);vec2 d=f-c;d.y*=1.12;
 float k=length(d)/r,m=smoothstep(1.,.78,k)*step(1.-fill,h12(id+7.3));
 return vec3(d/r*m,m);}
/* moving beads (simulated in JS): x,y in canvas px (y down), radius, on */
uniform vec4 uDrops[16];uniform sampler2D uTrail,uWrite;uniform float uRoom;
vec3 beads(vec2 px,vec2 g){
 vec3 best=vec3(0.);vec2 side=vec2(-g.y,g.x);
 for(int i=0;i<16;i++){vec4 d=uDrops[i];if(d.w<.5)continue;
  vec2 v=px-d.xy;float along=dot(v,g),across=dot(v,side);
  float k=length(vec2(across,along*(along>0.?.78:1.05)))/d.z;    /* heavier front edge in the direction of travel */
  float m=smoothstep(1.,.74,k);if(m>best.z)best=vec3(v/d.z*m,m);}
 return best;}
void main(){
 vec2 px=vec2(vUv.x,1.-vUv.y)*uRes;              /* pixels, y down */
 vec2 g=normalize(uGrav+vec2(0.,1e-4));
 vec3 b=uMove>.5?beads(px,g):vec3(0.);
 float trail=texture(uTrail,vUv).r;               /* wet paths stay where the beads went */
 float wr=texture(uWrite,vUv).r*uRoom;            /* finger-writing in the fog (rooms) */
 vec3 big=still(px,15.,.28),fine=still(px+vec2(5.,9.),6.,.32);
 vec3 tr=still(px+vec2(2.,1.),5.,.75)*trail;      /* beads left behind in trails */
 big*=(1.-max(trail,wr));fine*=(1.-max(trail,wr));
 vec3 eb=still(px+vec2(3.,7.),4.,.85)*smoothstep(.12,.45,wr)*(1.-smoothstep(.55,.9,wr)); /* beads at stroke edges */
 big*=1.-.75*uRoom;fine*=1.-.8*uRoom;              /* the pane is breathed on: fewer, quieter beads */
 float m=max(max(max(big.z,fine.z*.85),max(b.z,tr.z*.75)),eb.z*.8);
 vec2 n=big.xy*big.z+fine.xy*fine.z*.7+b.xy*b.z+tr.xy*tr.z+eb.xy*eb.z;
 float fog=uFog*mix(.82,1.12,smoothstep(0.,1.,px.y/uRes.y))*(1.-trail*.9)*(1.-m*.7);
 vec3 clear=view(vUv,.6),milk=view(vUv,4.6)*.9+vec3(.11);
 fog=mix(fog,.985,uRoom)*(1.-wr*.97);
 milk=mix(milk,vec3(.86,.89,.885),.72*uRoom);       /* rooms: an even, breathed-on pane */
 vec3 col=mix(clear,milk+vec3(.04)*uRoom,clamp(fog,0.,1.));
 col=mix(col,mix(col*.62,vec3(.17,.2,.21),.45),wr*uRoom);   /* letters: a consistent depth wherever they are */
 /* a drop is a tiny lens: sharp, inverted view of what is behind it */
 vec2 ro=vec2(-n.x,n.y)*.045;
 vec3 drop=view(vUv+ro,.2)*1.06;
 drop*=1.-.28*smoothstep(.2,1.,dot(n,g));         /* darker rim on the leading (downhill) side */
 float spec=pow(max(dot(normalize(n+1e-4),normalize(vec2(-.55,-.8))),0.),7.)*smoothstep(.35,.9,length(n));
 col=mix(col,drop,clamp(m,0.,1.))+spec*.5*m;
 outColor=vec4(col,1.);}`;

let gl,prog,canvas,root,uni={},tex=[],phase=null,raf=0,last=0,running=false,active=false;
/* moving beads live in CSS pixels on the glass; their trails are painted into a small wetness map */
const N=12,drops=[],dropBuf=new Float32Array(64);let tc,tctx,trailTex,fadeAt=0,trailDirty=true;
const rnd=Math.random;
function spawn(d,w,h,anywhere){d.x=rnd()*w;d.y=anywhere?rnd()*h:rnd()*h*.6;d.r=3.4+rnd()*3.6;d.rest=anywhere?rnd()*6:.5+rnd()*5;d.v=0;d.burst=0;d.target=0;d.dist=0;d.ph=rnd()*6.3}
function simulate(dt,gx,gy){
 const w=canvas.clientWidth,h=canvas.clientHeight;if(!w||!h)return;
 if(tc.width!==Math.ceil(w/3)||tc.height!==Math.ceil(h/3)){tc.width=Math.ceil(w/3);tc.height=Math.ceil(h/3);trailDirty=true}
 if(!drops.length)for(let i=0;i<N;i++){const d={};spawn(d,w,h,true);drops.push(d)}
 const now=performance.now();
 if(now>fadeAt){fadeAt=now+500;tctx.globalCompositeOperation='destination-out';tctx.fillStyle='rgba(0,0,0,.03)';tctx.fillRect(0,0,tc.width,tc.height);trailDirty=true}
 tctx.globalCompositeOperation='source-over';tctx.strokeStyle='rgba(255,255,255,.85)';tctx.lineCap='round';
 const sx=-gy,sy=gx;                                   /* sideways, for a meandering path */
 for(const d of drops){
  if(d.burst<=0){d.v=0;d.rest-=dt;if(d.rest<=0){d.burst=.5+rnd()*2.6;d.target=18+rnd()*46}continue}
  d.v+=(d.target-d.v)*Math.min(1,dt*3);d.burst-=dt;if(d.burst<=0)d.rest=.25+rnd()*2.8;   /* stick-slip */
  const wob=Math.sin(d.ph+d.dist*.07)*.32;let dx=gx+sx*wob,dy=gy+sy*wob;const l=Math.hypot(dx,dy)||1;dx/=l;dy/=l;
  const nx=d.x+dx*d.v*dt,ny=d.y+dy*d.v*dt;
  tctx.lineWidth=Math.max(1,d.r*1.1/3);tctx.beginPath();tctx.moveTo(d.x/3,d.y/3);tctx.lineTo(nx/3,ny/3);tctx.stroke();trailDirty=true;
  d.dist+=d.v*dt;d.x=nx;d.y=ny;
  if(d.x<-20||d.x>w+20||d.y<-20||d.y>h+20)spawn(d,w,h,false);
 }
}
function uploadDrops(){
 const k=canvas.width/(canvas.clientWidth||1);
 drops.forEach((d,i)=>{dropBuf[i*4]=d.x*k;dropBuf[i*4+1]=d.y*k;dropBuf[i*4+2]=d.r*k;dropBuf[i*4+3]=1});
 gl.uniform4fv(uni.uDrops,dropBuf);
 if(trailDirty){gl.activeTexture(gl.TEXTURE4);gl.bindTexture(gl.TEXTURE_2D,trailTex);gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL,true);
  gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,tc);trailDirty=false}
}
let room=0,roomT=0,writeTex,photoIx=0,photoIm=null,shown='',showing={src:'',title:''};
let tx=0,ty=0,cx=0,cy=0,grav=0,gravT=0,checkAt=0,quality=1,slow=0,frames=0;
const reduce=()=>matchMedia('(prefers-reduced-motion: reduce)').matches;
function compile(type,src){const s=gl.createShader(type);gl.shaderSource(s,src);gl.compileShader(s);if(!gl.getShaderParameter(s,gl.COMPILE_STATUS))throw new Error(gl.getShaderInfoLog(s));return s}
function load(src){return new Promise((ok,no)=>{const im=new Image();im.decoding='async';im.onload=()=>ok(im);im.onerror=()=>no(new Error('missing '+src));im.src=src})}
function uploadLayer(i,src){gl.activeTexture(gl.TEXTURE0+i);gl.bindTexture(gl.TEXTURE_2D,tex[i]);
 gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL,true);gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL,true);
 gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,src);gl.generateMipmap(gl.TEXTURE_2D)}
const empty=(()=>{const c=document.createElement('canvas');c.width=c.height=1;return c})();
async function setPhase(p,base,force){
 const key=usesPhoto(p)?'photo'+photoIx:p;
 if(key===shown&&!force){phase=p;gl.uniform1f(uni.uFog,FOG[p]);gl.uniform4fv(uni.uGrade,GRADE[p]||[1,1,1,0]);return}
 if(usesPhoto(p)){
  const ph=PHOTOS[photoIx];
  try{photoIm=await load(base+ph.src);uploadLayer(0,photoIm);for(let i=1;i<4;i++)uploadLayer(i,empty);
   shown=key;phase=p;showing={src:base+ph.src,title:ph.title};gl.uniform1f(uni.uFog,FOG[p]);gl.uniform4fv(uni.uGrade,GRADE[p]);frameView();return}
  catch(e){p=p==='dawn'?'dawn':'day'}           /* photo missing: use the generated scene for this light */
 }
 const ims=await Promise.all(LAYERS.map(l=>load(base+'land/'+p+'-'+l+'.webp')));
 ims.forEach((im,i)=>uploadLayer(i,im));photoIm=null;
 shown=p;phase=p;showing={src:base+'land/'+p+'-flat.webp',title:'Window view, '+p};
 gl.uniform1f(uni.uFog,FOG[p]);gl.uniform4fv(uni.uGrade,[1,1,1,0]);frameView();
}
/* where the image sits on the glass: generated layers fill 9:16; photos use their resting centre */
function frameView(){
 if(!gl)return;const w=canvas.clientWidth||1,h=canvas.clientHeight||1,va=w/h;
 if(!photoIm){const ta=540/960;gl.uniform2f(uni.uCenter,.5,.5);gl.uniform2f(uni.uCover,va>ta?1:va/ta,va>ta?ta/va:1);return}
 const pa=photoIm.naturalWidth/photoIm.naturalHeight,sy=1/1.25,sx=sy*va/pa,m=.035;
 const c=PHOTOS[photoIx].centre;
 const ccx=Math.max(sx/2+m,Math.min(1-sx/2-m,c[0])),ccy=Math.max(sy/2+m,Math.min(1-sy/2-m,c[1]));
 gl.uniform2f(uni.uCenter,ccx,1-ccy);gl.uniform2f(uni.uCover,sx*1.3,sy*1.3);
}
function resize(){
 const dpr=Math.min(devicePixelRatio||1,1.5)*quality,w=Math.round(canvas.clientWidth*dpr),h=Math.round(canvas.clientHeight*dpr);
 if(canvas.width!==w||canvas.height!==h){canvas.width=w;canvas.height=h;gl.viewport(0,0,w,h)}
 const va=w/h,ta=540/960;  /* cover-fit the 9:16 layers */
 gl.uniform2f(uni.uRes,w,h);frameView();
}
function frame(t){
 raf=0;if(!running)return;
 if(t-last<48){raf=requestAnimationFrame(frame);return}   /* ~20 fps is plenty for glass and kind to the battery */
 const dt=Math.min(.1,(t-last)/1000);
 /* adaptive resolution: if frames arrive late, draw fewer pixels (never below 55%) */
 if(last){frames++;if(t-last>80)slow++;if(frames>=60){if(slow>20&&quality>.56)quality*=.8;frames=0;slow=0}}
 last=t;
 const k=1-Math.exp(-dt*7);cx+=(tx-cx)*k;cy+=(ty-cy)*k;room+=(roomT-room)*(1-Math.exp(-dt*5));gl.uniform1f(uni.uRoom,room);grav+=(gravT-grav)*(1-Math.exp(-dt*2));
 const still=reduce();
 const off=[];DEPTH.forEach((d,i)=>{const k=photoIm&&i===0?.5:d;off.push(still?0:cx*k*.055,still?0:cy*k*.04)});
 gl.uniform2fv(uni.uOff,off);
 const gx=still?0:Math.sin(grav),gy=Math.cos(grav);gl.uniform2f(uni.uGrav,gx,gy);
 if(!still)simulate(dt,gx,gy);
 gl.uniform1f(uni.uTime,t/1000);gl.uniform1f(uni.uMove,still?0:1);
 resize();uploadDrops();gl.drawArrays(gl.TRIANGLES,0,3);
 if(t>checkAt){checkAt=t+15*60000;refreshPhase()}
 raf=requestAnimationFrame(frame);
}
let baseUrl='assets/';
function refreshPhase(){setPhase(phaseOf(new Date().getHours()),baseUrl).catch(()=>{})}
function start(){if(active&&!running&&!document.hidden){running=true;last=0;raf=requestAnimationFrame(frame)}}
function stop(){running=false;if(raf)cancelAnimationFrame(raf);raf=0}
async function init(rootEl,opts={}){
 root=rootEl;baseUrl=opts.base||'assets/';
 canvas=document.createElement('canvas');canvas.id='scene';canvas.setAttribute('aria-hidden','true');
 gl=canvas.getContext('webgl2',{alpha:false,antialias:false,depth:false,stencil:false,powerPreference:'low-power',preserveDrawingBuffer:false});
 if(!gl)return false;
 try{
  prog=gl.createProgram();gl.attachShader(prog,compile(gl.VERTEX_SHADER,VS));gl.attachShader(prog,compile(gl.FRAGMENT_SHADER,FS));gl.linkProgram(prog);
  if(!gl.getProgramParameter(prog,gl.LINK_STATUS))throw new Error(gl.getProgramInfoLog(prog));
  gl.useProgram(prog);
  const buf=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,buf);gl.bufferData(gl.ARRAY_BUFFER,new Float32Array([-1,-1,3,-1,-1,3]),gl.STATIC_DRAW);
  const loc=gl.getAttribLocation(prog,'aPos');gl.enableVertexAttribArray(loc);gl.vertexAttribPointer(loc,2,gl.FLOAT,false,0,0);
  for(const n of ['uRes','uCover','uGrav','uCenter','uGrade','uOff','uTime','uFog','uMove','uDrops','uRoom'])uni[n]=gl.getUniformLocation(prog,n);
  for(let i=0;i<4;i++){const t=gl.createTexture();gl.activeTexture(gl.TEXTURE0+i);gl.bindTexture(gl.TEXTURE_2D,t);
   gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR_MIPMAP_LINEAR);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.LINEAR);
   gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE);
   gl.uniform1i(gl.getUniformLocation(prog,'uL'+i),i);tex.push(t)}
  tc=document.createElement('canvas');tc.width=tc.height=4;tctx=tc.getContext('2d');
  trailTex=gl.createTexture();gl.activeTexture(gl.TEXTURE4);gl.bindTexture(gl.TEXTURE_2D,trailTex);
  for(const [k,v] of [[gl.TEXTURE_MIN_FILTER,gl.LINEAR],[gl.TEXTURE_MAG_FILTER,gl.LINEAR],[gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE],[gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE]])gl.texParameteri(gl.TEXTURE_2D,k,v);
  gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,tc);gl.uniform1i(gl.getUniformLocation(prog,'uTrail'),4);
  writeTex=gl.createTexture();gl.activeTexture(gl.TEXTURE5);gl.bindTexture(gl.TEXTURE_2D,writeTex);
  for(const [k,v] of [[gl.TEXTURE_MIN_FILTER,gl.LINEAR],[gl.TEXTURE_MAG_FILTER,gl.LINEAR],[gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE],[gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE]])gl.texParameteri(gl.TEXTURE_2D,k,v);
  gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,empty);gl.uniform1i(gl.getUniformLocation(prog,'uWrite'),5);
  const pipe=root.querySelector('#pipe');root.insertBefore(canvas,pipe);
  try{const v=Number(localStorage.getItem(KEY));if(Number.isInteger(v))photoIx=((v%PHOTOS.length)+PHOTOS.length)%PHOTOS.length}catch{}
  await setPhase(phaseOf(new Date().getHours()),baseUrl);
 }catch(e){canvas.remove();gl=null;return false}
 canvas.addEventListener('webglcontextlost',e=>{e.preventDefault();stop();active=false;root.classList.remove('scene-gl')});
 active=true;root.classList.add('scene-gl');checkAt=performance.now()+15*60000;
 document.addEventListener('visibilitychange',()=>document.hidden?stop():start());
 start();return true;
}
/* beta/gamma as the page receives them (45 = resting centre). */
function tilt(beta,gamma){
 if(!active||!Number.isFinite(beta)||!Number.isFinite(gamma))return false;
 tx=Math.max(-1,Math.min(1,gamma/32));ty=Math.max(-1,Math.min(1,(beta-45)/40));
 gravT=Math.max(-.7,Math.min(.7,gamma*Math.PI/180));
 return true;
}
/* one unlock = the next photograph (and the light re-checked against the clock) */
function unlock(){if(!active)return;photoIx=(photoIx+1)%PHOTOS.length;try{localStorage.setItem(KEY,String(photoIx))}catch{}
 setPhase(phaseOf(new Date().getHours()),baseUrl).catch(()=>{})}
/* rooms: thicken the fog and show finger-writing from a mask canvas (white = cleared) */
function setRoom(on){roomT=on?1:0;if(!on)setTimeout(()=>{if(roomT===0&&gl)writeMask(empty)},900)}
function writeMask(c){if(!gl)return;gl.activeTexture(gl.TEXTURE5);gl.bindTexture(gl.TEXTURE_2D,writeTex);gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL,true);gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL,true);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,c||empty)}
window.TLPScene={room:setRoom,write:writeMask,init,tilt,unlock,active:()=>active,phase:()=>phase,setPhase:p=>setPhase(p,baseUrl,true),source:()=>showing.src,title:()=>showing.title};
})();
