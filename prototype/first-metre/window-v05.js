/* Wet window: local photographic camera, fixed water refraction, demand-driven rendering. */
(function(){
'use strict';
const D=Math.PI/180,KEY='tlp.window.scene.v1',PANO='assets/window-pano.jpg',PREVIEW='assets/window-pano-preview.jpg';
const scenes=[{yaw:2.45,centre:[.20,.50],photo:'assets/window-0.webp',title:'Mottistone Common'},{yaw:-2.8,centre:[.395,.447],photo:'assets/window-1.webp',title:'Newtown field'},{yaw:-.65,centre:[.566,.526],photo:'assets/window-2.webp',title:'Skinners Hill'}];
const clamp=(x,a,b)=>Math.max(a,Math.min(b,x)),reduce=()=>matchMedia('(prefers-reduced-motion: reduce)').matches;
function angle(b,g){return [16*Math.tanh(g/35)*D,13*Math.tanh((b-45)/40)*D,-4*Math.tanh(g/45)*D]}
function ray(u,v,asp,yaw,pitch,roll){
 let x=(u-.5)*1.06*asp,y=(.5-v)*1.06,z=1;
 let c=Math.cos(roll),s=Math.sin(roll);[x,y]=[c*x-s*y,s*x+c*y];
 c=Math.cos(pitch);s=Math.sin(pitch);[y,z]=[c*y+s*z,-s*y+c*z];
 c=Math.cos(yaw);s=Math.sin(yaw);return [c*x+s*z,y,-s*x+c*z]
}
function sphereUV([x,y,z]){return [((.5+Math.atan2(x,z)/(2*Math.PI))%1+1)%1,.5-Math.asin(clamp(y/Math.hypot(x,y,z),-1,1))/Math.PI]}
// Keep subjects beside the housing. Ease the crop back to centre in wide windows.
function framing(a,v,centre=[.5,.5]){
 const weight=clamp((1.1-v)/.48,0,1);
 const cx=.5+(centre[0]-.5)*weight,cy=.5+(centre[1]-.5)*weight;
 const t=Math.max(1.21,.82+.51*v,1.48*v/a);
 return [cx,cy,1/(2*t*a),1/(2*t)]
}
function photoUV([x,y,z],a,v,centre){
 const [cx,cy,sx,sy]=framing(a,v,centre);
 return [cx+x/z*sx,cy-y/z*sy]
}
const vs='attribute vec2 a;varying vec2 v;void main(){v=(a+1.0)*0.5;gl_Position=vec4(a,0.0,1.0);}';
const fs='precision mediump float;varying vec2 v;uniform sampler2D world,water;uniform vec3 camera;uniform vec2 pixel;uniform float aspect,kind,heading;uniform vec4 crop;'
+'float heightAt(vec2 uv){return texture2D(water,uv).r;}'
+'vec3 direction(vec2 uv){vec2 q=(vec2(uv.x,1.0-uv.y)-0.5)*1.06*vec2(aspect,1.0);float c=cos(camera.z),s=sin(camera.z);q=mat2(c,s,-s,c)*q;vec3 d=vec3(q,1.0);c=cos(camera.y);s=sin(camera.y);d.yz=vec2(c*d.y+s*d.z,-s*d.y+c*d.z);c=cos(camera.x+heading);s=sin(camera.x+heading);return vec3(c*d.x+s*d.z,d.y,-s*d.x+c*d.z);}'
+'vec2 lookup(vec3 d){if(kind>0.5){d=normalize(d);return vec2(fract(0.5+atan(d.x,d.z)/6.2831853),0.5-asin(clamp(d.y,-1.0,1.0))/3.14159265);}return clamp(crop.xy+vec2(d.x,-d.y)/max(0.01,d.z)*crop.zw,0.002,0.998);}'
+'void main(){vec2 uv=vec2(v.x,1.0-v.y);float h=heightAt(uv);vec2 g=vec2(heightAt(uv+vec2(pixel.x,0.0))-heightAt(uv-vec2(pixel.x,0.0)),heightAt(uv+vec2(0.0,pixel.y))-heightAt(uv-vec2(0.0,pixel.y)));'
+'vec3 col=texture2D(world,lookup(direction(uv-g*0.010))).rgb;float grey=dot(col,vec3(0.299,0.587,0.114));col=mix(col,vec3(grey),0.38);'
+'float mist=0.15+0.10*pow(abs(uv.x-0.5)*2.0,1.8);col=mix(col,vec3(0.78,0.82,0.81),mist);float rim=dot(g,vec2(-0.55,-0.38));col=col*(1.0-0.24*max(0.0,-rim))+vec3(0.85,0.91,0.93)*max(0.0,rim)*0.46;col=mix(col,col*0.88+0.04,h*0.13);gl_FragColor=vec4(clamp(col,0.0,1.0),1.0);}';
let frame=framing(1,1),centre=[.5,.5];
let root,land,glass,canvas,fallback,gl,program,worldTex,waterTex,U={},ready=false,scene=0,source=PREVIEW,title='Matthew Petroff — photographic panorama (CC BY-SA 3.0)',token=0,photo=null,kind=1,heading=0,pose=[0,0,0],target=[0,0,0],raf=0,loaded=false,base=null;
function random(seed){return()=>{seed=(Math.imul(seed,1664525)+1013904223)>>>0;return seed/4294967296}}
function wet(w,h){
 const c=document.createElement('canvas');c.width=w;c.height=h;const g=c.getContext('2d');g.fillStyle='#000';g.fillRect(0,0,w,h);const r=random(709);
 function bead(x,y,rx,ry,a){g.save();g.translate(x,y);g.rotate((r()-.5)*.38);g.scale(rx,ry);const q=g.createRadialGradient(-.15,-.25,.02,0,0,1);q.addColorStop(0,'rgba(255,255,255,'+a+')');q.addColorStop(.67,'rgba(255,255,255,'+a*.8+')');q.addColorStop(1,'rgba(255,255,255,0)');g.fillStyle=q;g.beginPath();g.arc(0,0,1,0,Math.PI*2);g.fill();g.restore()}
 for(let i=0;i<560;i++){const x=r()*w,y=r()*h,s=.45+Math.pow(r(),3)*4.1;if(r()<.20+.2*Math.sin(y/h*9+x/w*5))continue;bead(x,y,s,s*(1.05+r()*.75),.36+r()*.56)}
 for(let i=0;i<21;i++){const x=r()*w,y=r()*h,l=12+r()*115;g.strokeStyle='rgba(220,220,220,'+(.12+r()*.20)+')';g.lineWidth=.7+r()*1.4;g.lineCap='round';g.beginPath();g.moveTo(x,y);g.bezierCurveTo(x+2,y+l*.3,x-3,y+l*.7,x+r()*4-2,y+l);g.stroke();bead(x,y,1.4+r()*1.8,2+r()*3,.8)}return c
}
function fallbackRain(w,h){glass.width=w;glass.height=h;const g=glass.getContext('2d');if(!g)return;const r=random(709);for(let i=0;i<270;i++){const x=r()*w,y=r()*h,s=.4+Math.pow(r(),3)*2.5;g.beginPath();g.ellipse(x,y,s,s*1.35,.1,0,Math.PI*2);g.fillStyle='rgba(34,44,46,.11)';g.fill();g.strokeStyle='rgba(243,248,250,.45)';g.lineWidth=.45;g.stroke()}for(let i=0;i<17;i++){const x=r()*w,y=r()*h;g.beginPath();g.moveTo(x,y);g.quadraticCurveTo(x+2,y+24,x-1,y+25+r()*75);g.strokeStyle='rgba(255,255,255,.25)';g.lineWidth=.6;g.stroke()}}
function texture(unit){gl.activeTexture(gl.TEXTURE0+unit);const t=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,t);for(const [k,v] of [[gl.TEXTURE_MIN_FILTER,gl.LINEAR],[gl.TEXTURE_MAG_FILTER,gl.LINEAR],[gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE],[gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE]])gl.texParameteri(gl.TEXTURE_2D,k,v);return t}
function upload(t,u,im){gl.activeTexture(gl.TEXTURE0+u);gl.bindTexture(gl.TEXTURE_2D,t);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,im)}
function shader(type,src){const s=gl.createShader(type);gl.shaderSource(s,src);gl.compileShader(s);if(!gl.getShaderParameter(s,gl.COMPILE_STATUS))throw Error(gl.getShaderInfoLog(s));return s}
function setup(){try{gl=canvas.getContext('webgl',{alpha:false,antialias:false,powerPreference:'low-power'});if(!gl)return false;program=gl.createProgram();gl.attachShader(program,shader(gl.VERTEX_SHADER,vs));gl.attachShader(program,shader(gl.FRAGMENT_SHADER,fs));gl.linkProgram(program);if(!gl.getProgramParameter(program,gl.LINK_STATUS))throw Error(gl.getProgramInfoLog(program));gl.useProgram(program);const v=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,v);gl.bufferData(gl.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,-1,1,1,1]),gl.STATIC_DRAW);const a=gl.getAttribLocation(program,'a');gl.enableVertexAttribArray(a);gl.vertexAttribPointer(a,2,gl.FLOAT,false,0,0);for(const n of ['world','water','camera','pixel','aspect','crop','kind','heading'])U[n]=gl.getUniformLocation(program,n);worldTex=texture(0);waterTex=texture(1);gl.uniform1i(U.world,0);gl.uniform1i(U.water,1);return true}catch(e){console.warn('TLP window fallback',e);gl=null;return false}}
function uploadPhoto(im){const max=Math.min(3072,gl.getParameter(gl.MAX_TEXTURE_SIZE)),s=Math.min(1,max/Math.max(im.naturalWidth,im.naturalHeight));if(s<1){const c=document.createElement('canvas');c.width=Math.round(im.naturalWidth*s);c.height=Math.round(im.naturalHeight*s);c.getContext('2d').drawImage(im,0,0,c.width,c.height);upload(worldTex,0,c)}else upload(worldTex,0,im)}
function framePhoto(){
 const w=root.clientWidth,h=root.clientHeight;
 if(!w||!h||!photo||kind){
  fallback.style.backgroundSize='cover';fallback.style.backgroundPosition='center';return
 }
 frame=framing(photo.naturalWidth/photo.naturalHeight,w/h,centre);
 // The CSS pane includes 44% overscan on each edge. Match the resting WebGL crop.
 const [cx,cy,sx,sy]=frame,pw=h/(1.06*sy)*photo.naturalWidth/photo.naturalHeight,ph=h/(1.06*sy);
 fallback.style.backgroundSize=pw+'px '+ph+'px';
 fallback.style.backgroundPosition=(w*.94-cx*pw)+'px '+(h*.94-cy*ph)+'px'
}
function resize(){framePhoto();const w=root.clientWidth,h=root.clientHeight;if(!w||!h)return;const d=Math.min(1.5,window.devicePixelRatio||1,900/Math.max(w,h));canvas.width=Math.max(1,Math.round(w*d));canvas.height=Math.max(1,Math.round(h*d));fallbackRain(w,h);if(gl){const gw=Math.min(480,Math.round(w*1.2)),gh=Math.min(960,Math.round(h*1.2));upload(waterTex,1,wet(gw,gh));gl.viewport(0,0,canvas.width,canvas.height);gl.uniform2f(U.pixel,1/gw,1/gh);gl.uniform1f(U.aspect,w/h)}render()}
function render(){
 if(gl&&loaded&&photo){gl.uniform3f(U.camera,...pose);gl.uniform4f(U.crop,...frame);gl.uniform1f(U.kind,kind);gl.uniform1f(U.heading,kind?heading:0);gl.drawArrays(gl.TRIANGLE_STRIP,0,4);canvas.hidden=false;fallback.hidden=true;glass.hidden=true;return}
 canvas.hidden=true;fallback.hidden=false;glass.hidden=false;const f=root.clientHeight*.89;fallback.style.transform='perspective('+f+'px) translate3d('+(-Math.tan(pose[0])*f*.65)+'px,'+(Math.tan(pose[1])*f*.65)+'px,0) rotateZ('+(-pose[2]/D)+'deg) rotateX('+(-pose[1]/D)+'deg) rotateY('+(-pose[0]/D)+'deg)'
}
function tick(){raf=0;if(document.hidden)return;let diff=0;for(let i=0;i<3;i++){const d=target[i]-pose[i];pose[i]+=d*.30;diff=Math.max(diff,Math.abs(d))}if(diff<.0004)pose=target.slice();render();if(diff>=.0004)raf=requestAnimationFrame(tick)}
function schedule(){if(!raf&&!document.hidden)raf=requestAnimationFrame(tick)}
function orient(b,g){if(!ready||!Number.isFinite(b)||!Number.isFinite(g))return;const next=reduce()?[0,0,0]:angle(b,g);if(next.every((v,i)=>Math.abs(v-target[i])<.0004))return;target=next;schedule()}
function browserOrient(b,g){if(window.__tlpNativeTilt||window.TLPNative?.dispatch||!Number.isFinite(b)||!Number.isFinite(g))return;if(!base)base=[b,g];orient(45+(((b-base[0]+540)%360)-180)*2.5,(g-base[1])*2.5)}
function load(url){return new Promise((res,rej)=>{const im=new Image();im.onload=()=>res(im);im.onerror=rej;im.src=url})}
async function show(n){scene=((n%scenes.length)+scenes.length)%scenes.length;try{localStorage.setItem(KEY,String(scene))}catch{}const own=++token,chosen=scenes[scene];let im=null,k=0;try{im=await load(chosen.photo)}catch{k=1;try{im=await load(PANO)}catch{}}if(own!==token)return;heading=chosen.yaw;kind=k;photo=im;centre=chosen.centre;framePhoto();source=k?PREVIEW:chosen.photo;title=k?'Matthew Petroff — photographic panorama (CC BY-SA 3.0)':chosen.title+' — Shlumble (CC0)';fallback.style.backgroundImage='url("'+source+'")';if(gl&&im){try{uploadPhoto(im);loaded=true}catch(e){console.warn('TLP panorama upload fallback',e);loaded=false}}else loaded=false;render()}
function unlock(){base=null;show(scene+1)}
function init(r,l,g){root=r;land=l;glass=g;land.classList.add('window-world');fallback=document.createElement('div');fallback.className='window-fallback';fallback.style.backgroundImage='url("'+PREVIEW+'")';canvas=document.createElement('canvas');canvas.className='window-camera';canvas.hidden=true;canvas.setAttribute('aria-hidden','true');land.replaceChildren(fallback,canvas);canvas.addEventListener('webglcontextlost',e=>{e.preventDefault();gl=null;loaded=false;render()});canvas.addEventListener('webglcontextrestored',()=>{if(setup()){resize();if(photo){try{uploadPhoto(photo);loaded=true}catch{}render()}}});setup();ready=true;resize();window.addEventListener('resize',resize);document.addEventListener('visibilitychange',()=>{if(document.hidden){if(raf)cancelAnimationFrame(raf);raf=0}else{render();schedule()}});const mq=matchMedia('(prefers-reduced-motion: reduce)');mq.addEventListener?.('change',()=>{if(mq.matches){pose=target=[0,0,0];render()}});let n=0;try{const v=Number(localStorage.getItem(KEY));if(Number.isInteger(v))n=v}catch{}show(n)}
window.TLPWindow={init,orient,browserOrient,unlock,source:()=>source,title:()=>title,math:{angle,ray,sphereUV,photoUV,framing},shaders:{vs,fs}};
})();