/* Waiting notifications as glowing bubbles in the housing's cyan glass tube.
   Native calls TLPNotices.set([{app,count}], allowed): labels and counts only, never content.
   One bubble per app (max 6), hue from the app name, size from the count; they drift slowly upward.
   Tapping the tube opens the native reader (which explains notification access if it is off). */
(function(){
'use strict';
const TUBE={x:26.0,y:24.0,w:6.8,h:10.9};   /* % of the v0.5 housing art (measured from its pixels) */
const HUES=[350,24,48,130,190,215,265,300];
const css=`.tlp-notices{position:absolute;z-index:3;border-radius:40%/8%;overflow:hidden;pointer-events:none}
.tlp-notices-hit{position:absolute;z-index:3;min-width:44px;min-height:44px;transform:translate(-50%,-50%);background:none;border:0;padding:0;cursor:pointer;-webkit-tap-highlight-color:transparent}
.tlp-bubble{position:absolute;left:50%;border-radius:50%;transform:translate(-50%,0);animation:tlp-rise var(--d,9s) linear infinite;animation-delay:var(--o,0s);
 background:radial-gradient(circle at 38% 34%,#fff 0 12%,hsl(var(--h) 95% 72%) 34%,hsl(var(--h) 90% 55% / .55) 62%,transparent 72%);
 box-shadow:0 0 6px 2px hsl(var(--h) 100% 70% / .65),0 0 14px 4px hsl(var(--h) 100% 65% / .3)}
@keyframes tlp-rise{0%{top:100%;opacity:0}12%{opacity:1}50%{transform:translate(calc(-50% + 1.5px),0)}88%{opacity:1}100%{top:-12%;opacity:0;transform:translate(calc(-50% - 1px),0)}}
@media(prefers-reduced-motion:reduce){.tlp-bubble{animation:none;top:calc(var(--s) * 1%)}}`;
let ground,box,hit,groups=[],allowed=false;
function hue(name){let h=0;for(const c of name)h=(h*31+c.charCodeAt(0))>>>0;return HUES[h%HUES.length]}
function place(){
 if(!ground)return;
 if(box.parentNode!==ground)ground.append(box);
 if(hit.parentNode!==ground)ground.append(hit);
 Object.assign(box.style,{left:TUBE.x+'%',top:TUBE.y+'%',width:TUBE.w+'%',height:TUBE.h+'%'});
 Object.assign(hit.style,{left:(TUBE.x+TUBE.w/2)+'%',top:(TUBE.y+TUBE.h/2)+'%',width:TUBE.w+'%',height:TUBE.h+'%'});
}
function render(){
 box.replaceChildren();
 const shown=groups.slice(0,6);
 shown.forEach((g,i)=>{
  const b=document.createElement('i');b.className='tlp-bubble';
  const size=Math.min(16,7+Math.log2(1+g.count)*3);
  b.style.cssText=`--h:${hue(g.app)};--d:${8+i*1.7}s;--o:${-i*2.3}s;--s:${85-i*14};width:${size}px;height:${size}px`;
  box.append(b);
 });
 const total=groups.reduce((n,g)=>n+g.count,0);
 hit.setAttribute('aria-label',!allowed?'Notifications: switch on bubbles':total?`${total} notification${total>1?'s':''}: `+groups.map(g=>`${g.app} ${g.count}`).join(', '):'No notifications waiting');
}
function set(list,isAllowed){
 allowed=!!isAllowed;
 groups=Array.isArray(list)?list.filter(g=>g&&typeof g.app==='string'&&Number.isFinite(g.count)&&g.count>0).map(g=>({app:g.app.slice(0,40),count:Math.min(99,g.count|0)})):[];
 render();return true;
}
function init(dispatch){
 ground=document.querySelector('#ground');
 if(!ground||!window.TLPCapabilities?.notices)return;
 const st=document.createElement('style');st.textContent=css;document.head.append(st);
 box=document.createElement('div');box.className='tlp-notices';box.setAttribute('aria-hidden','true');
 hit=document.createElement('button');hit.type='button';hit.className='tlp-notices-hit';
 hit.addEventListener('click',()=>dispatch('openNotices',{}));
 place();render();
 new MutationObserver(()=>{if(box.parentNode!==ground||hit.parentNode!==ground)place()}).observe(ground,{childList:true});
}
window.TLPNotices={init,set};
})();
