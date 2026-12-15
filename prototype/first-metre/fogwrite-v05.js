/* Rooms on the window: when a room opens, the pipe slides aside, the glass fogs over and the room's
   heading and buttons are written into the condensation with a finger (Caveat, OFL). The real DOM
   stays in place, invisible but tappable and readable by screen readers, so every room keeps its
   behaviour. Body text sits on the fog as dark ink; pictures are stuck on the glass like photos.
   Without the WebGL scene the same room shows on a frosted CSS panel. */
(function(){
'use strict';
const css=`@font-face{font-family:TLPHand;src:url(fonts/caveat-latin-500-normal.woff2) format('woff2');font-weight:500;font-display:block}
@font-face{font-family:TLPHand;src:url(fonts/caveat-latin-700-normal.woff2) format('woff2');font-weight:700;font-display:block}
#pipe{transition:transform .55s cubic-bezier(.3,.7,.2,1),opacity .45s}
.room-open #pipe{transform:translateX(-62%) rotate(-4deg);opacity:0;pointer-events:none}
.fog-room .chamber{background:transparent;color:#1c2426;padding:10px 20px 28px;scrollbar-width:none}
.fog-room .chamber::-webkit-scrollbar{display:none}
.fog-room .chamber h1,.fog-room .chamber button,.fog-room .chamber .music-chamber-key span{color:transparent!important;text-shadow:none!important}
.fog-room .chamber button{background:none!important;border:0!important;box-shadow:none!important;min-height:48px;font:500 30px TLPHand,cursive;text-align:left;padding:4px 2px;line-height:1}
.fog-room .chamber h1{font:700 50px TLPHand,cursive;margin:26px 0 8px;line-height:1}
.fog-room .chamber h2,.fog-room .chamber h3{color:#1f2a2c;font:700 27px/1.1 TLPHand,cursive;margin:10px 0 6px}
.fog-room .chamber p,.fog-room .chamber small,.fog-room .chamber label,.fog-room .chamber li{color:#1f2a2cdd;font:500 21px/1.15 TLPHand,cursive}
.fog-room .chamber small{font-size:17px;color:#1f2a2cb0}
.fog-room .chamber input,.fog-room .chamber textarea,.fog-room .chamber select{background:#ffffff8c;border:0;border-radius:10px;font:16px system-ui,sans-serif;color:#1c2426;box-shadow:inset 0 1px 3px #0002}
.fog-room .chamber img{border:6px solid #f4f2ec;border-bottom-width:22px;box-shadow:0 6px 16px #0004;transform:rotate(-1.6deg);max-width:92%;margin:8px auto 14px;display:block}
.fog-room .chamber .music-chamber{display:grid;grid-template-columns:1fr;gap:2px}
.fog-room .chamber .music-chamber-key{display:flex!important;flex-direction:row!important;align-items:center;min-height:58px!important;justify-content:flex-start!important;text-align:left!important;min-height:52px;width:100%;place-items:center start}
.fog-room .chamber .music-chamber-key span{text-align:left!important}
.fog-room .chamber .music-chamber-mark{display:none}
.fog-room .chamber .actions{display:grid;gap:0;margin:6px 0}
.fog-room #back{font:700 34px TLPHand,cursive;min-width:48px;min-height:48px;position:sticky;top:0}
.fog-css .chamber{background:#dfe5e3d6;-webkit-backdrop-filter:blur(10px);backdrop-filter:blur(10px)}
.fog-css .chamber h1,.fog-css .chamber button,.fog-css .chamber .music-chamber-key span{color:#1c2426!important}
@media(prefers-reduced-motion:reduce){#pipe{transition:none}}`;
let root,room,mask,ctx,open=false,raf=0,reveal=0,revealStart=0,fontReady=false;
const writable=el=>{const cs=getComputedStyle(el);return cs.visibility!=='hidden'&&cs.display!=='none'};
/* the bits of a room that get written: the heading, the back arrow, and every button's own text */
function targets(){
 const out=[];const add=(el,weight)=>{const t=(el.textContent||'').replace(/\s+/g,' ').trim();if(t&&writable(el))out.push({el,t,weight})};
 add(room.querySelector('#back'),700);add(room.querySelector('#roomTitle'),700);
 for(const b of room.querySelectorAll('#roomBody button')){
  const spans=b.querySelectorAll(':scope > span');
  if(spans.length)spans.forEach(s=>add(s,500));else add(b,500);
 }
 return out;
}
function draw(){
 raf=0;if(!open)return;
 const w=root.clientWidth,h=root.clientHeight;
 const k=Math.min(2,devicePixelRatio||1);
 if(mask.width!==Math.round(w*k)||mask.height!==Math.round(h*k)){mask.width=Math.round(w*k);mask.height=Math.round(h*k)}
 ctx.setTransform(1,0,0,1,0,0);ctx.clearRect(0,0,mask.width,mask.height);ctx.setTransform(k,0,0,k,0,0);
 const base=root.getBoundingClientRect(),now=performance.now(),list=targets();
 const reduce=matchMedia('(prefers-reduced-motion: reduce)').matches;
 ctx.fillStyle=ctx.strokeStyle='#fff';ctx.lineJoin=ctx.lineCap='round';ctx.textBaseline='middle';
 let animating=false;
 list.forEach((it,i)=>{
  const r=it.el.getBoundingClientRect();if(r.bottom<base.top||r.top>base.bottom)return;
  const cs=getComputedStyle(it.el);let size=parseFloat(cs.fontSize)||22;
  ctx.font=`${it.weight} ${size}px TLPHand, cursive`;
  const pad=parseFloat(cs.paddingLeft)||0,avail=Math.max(10,r.width-pad*2);
  let tw=ctx.measureText(it.t).width;if(tw>avail){size*=avail/tw;ctx.font=`${it.weight} ${size}px TLPHand, cursive`;tw=avail}
  const align=cs.textAlign,x=r.left-base.left+(align==='center'?(r.width-tw)/2:pad),y=r.top-base.top+r.height/2;
  /* handwriting reveal: each line wipes in left to right, staggered */
  const p=reduce?1:Math.max(0,Math.min(1,(now-revealStart-i*70)/(260+tw*2.2)));if(p<1)animating=true;
  ctx.save();ctx.beginPath();ctx.rect(x-6,y-size,(tw+12)*p,size*2);ctx.clip();
  ctx.lineWidth=Math.max(2.5,size*.12);ctx.strokeText(it.t,x,y);ctx.fillText(it.t,x,y);ctx.restore();
 });
 window.TLPScene?.write(mask);
 if(animating)raf=requestAnimationFrame(draw);
}
function schedule(){if(!raf)raf=requestAnimationFrame(draw)}
function sync(){
 const isOpen=!room.hidden,custom=isOpen&&!!room.querySelector('[data-fog="off"]'),fog=isOpen&&!custom;
 root.classList.toggle('room-open',isOpen);               // the pipe steps aside for any room
 if(fog===open){if(open){revealStart=performance.now();schedule()}return}
 open=fog;
 const gl=!!window.TLPScene?.active();
 root.classList.toggle('fog-room',open);root.classList.toggle('fog-css',open&&!gl);
 if(gl)TLPScene.room(open);
 if(open){revealStart=performance.now()+(gl?260:0);schedule()}
}
function init(){
 root=document.querySelector('#instrument');room=document.querySelector('#room');if(!root||!room)return;
 const st=document.createElement('style');st.textContent=css;document.head.append(st);
 mask=document.createElement('canvas');ctx=mask.getContext('2d');
 document.fonts?.load('500 22px TLPHand').then(()=>{fontReady=true;if(open)schedule()}).catch(()=>{});
 document.fonts?.load('700 40px TLPHand').catch(()=>{});
 new MutationObserver(sync).observe(room,{attributes:true,attributeFilter:['hidden']});
 new MutationObserver(()=>{sync();if(open){revealStart=performance.now();schedule()}}).observe(room.querySelector('#roomBody')||room,{childList:true,subtree:true,characterData:true});
 room.addEventListener('scroll',schedule,{passive:true});
 window.addEventListener('resize',schedule);
 sync();
}
window.TLPFogWrite={init,redraw:schedule};
})();
