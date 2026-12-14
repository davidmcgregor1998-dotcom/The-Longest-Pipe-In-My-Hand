/* TLP home composition v1. Shared by the home renderer and desktop editor. */
(function(){
const kinds=new Set(['body','clock','rainbow','notes','voice','camera','messages','calls','wallet','image']);
const actions={notes:'Write a note',voice:'Record voice',camera:'Camera',messages:'Messages',calls:'Phone',wallet:'Open inspiration'};
const icons={notes:'M6 19l2-6L18 3l3 3-10 10-5 3zm2-6 3 3',voice:'M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zm-6 9a6 6 0 0 0 12 0M12 18v4m-4 0h8',camera:'M3 7h5l2-3h4l2 3h5v13H3zM12 10a4 4 0 1 0 0 8 4 4 0 0 0 0-8',messages:'M3 4h18v12H10l-5 4v-4H3z',calls:'M7 3l4 5-3 3 5 5 3-3 5 4-2 4C11 21 3 13 3 5z'};
const defaultLayout={version:1,parts:[
{id:'body',kind:'body',x:0,y:0,w:100,h:100},
{id:'clock',kind:'clock',x:52.6,y:20.9,w:9,h:31.9},
{id:'notes',kind:'notes',x:36,y:39,w:15,h:9},
{id:'voice',kind:'voice',x:35,y:49,w:15,h:9},
{id:'camera',kind:'camera',x:34,y:59,w:15,h:9},
{id:'messages',kind:'messages',x:67,y:28,w:15,h:9},
{id:'calls',kind:'calls',x:67,y:38,w:15,h:9},
{id:'wallet',kind:'wallet',x:55,y:65,w:36,h:25},
{id:'rainbow',kind:'rainbow',x:49,y:55,w:17,h:7}
]};
const copy=o=>JSON.parse(JSON.stringify(o));
function validate(input){
if(!input||input.version!==1||!Array.isArray(input.parts)||input.parts.length>40)throw Error('Expected a version 1 layout with up to 40 parts.');
const ids=new Set(), unique=new Set();
const parts=input.parts.map(p=>{
if(!p||typeof p.id!=='string'||!/^[a-z0-9_-]{1,40}$/i.test(p.id)||ids.has(p.id)||!kinds.has(p.kind))throw Error('Invalid or duplicate part.');ids.add(p.id);
if(p.kind!=='image'){if(unique.has(p.kind))throw Error('Duplicate built-in part: '+p.kind);unique.add(p.kind)}
const out={id:p.id,kind:p.kind};for(const k of ['x','y','w','h']){if(!Number.isFinite(p[k]))throw Error('Invalid geometry');out[k]=Math.round(p[k]*10)/10}
if(out.x<0||out.y<0||out.w<1||out.h<1||out.x+out.w>100.01||out.y+out.h>100.01)throw Error('Part must fit the home viewport.');
if(p.kind==='image'){if(typeof p.src!=='string'||p.src.length>1500000||!/^data:image\/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$/.test(p.src))throw Error('Use a small local PNG, JPEG or WebP image.');out.src=p.src}
return out});
for(const k of ['body','clock','notes','voice','camera','messages','calls','wallet'])if(!unique.has(k))throw Error('Missing essential part: '+k);
return {version:1,parts}
}
const ns='http://www.w3.org/2000/svg';
function svgEl(tag,attrs={}){const e=document.createElementNS(ns,tag);for(const [k,v] of Object.entries(attrs))e.setAttribute(k,v);return e}
function icon(k){const pixel=window.TLPPixels?.icon(k);if(pixel)return pixel;const e=svgEl('svg',{viewBox:'0 0 24 24','aria-hidden':'true',fill:'none',stroke:'currentColor','stroke-width':'1.6','stroke-linecap':'round','stroke-linejoin':'round'});e.append(svgEl('path',{d:icons[k]}));return e}
function render(target,layout,options={}){
const clean=validate(layout);target.replaceChildren();target.classList.add('tlp-home');
const base=options.assetBase||'assets/';
for(const p of clean.parts){let e;
if(actions[p.kind]){e=document.createElement('button');e.type='button';e.setAttribute('aria-label',actions[p.kind]);e.dataset.action=p.kind;}
else e=document.createElement('div');
e.dataset.part=p.id;e.className='tlp-part tlp-'+p.kind;
Object.assign(e.style,{left:p.x+'%',top:p.y+'%',width:p.w+'%',height:p.h+'%'});
if(p.kind==='body'||p.kind==='image'){let im=document.createElement('img');im.src=p.kind==='body'?base+(options.bodyAsset||'home.webp'):p.src;im.alt='';im.draggable=false;e.append(im)}
else if(p.kind==='clock'){e.setAttribute('aria-label','Current time');let s=svgEl('svg',{viewBox:'0 0 32 166',preserveAspectRatio:'none',role:'img'});s.append(svgEl('g',{class:'tlp-digits',fill:'#e2e4d1'}));e.append(s)}
else if(p.kind==='wallet'){let im=document.createElement('img');im.src=base+'view0.webp';im.alt='Sample inspiration image';e.append(im);let tab=document.createElement('span');tab.className='tlp-wallet-tab';e.append(tab)}
else if(p.kind==='rainbow'){let s=svgEl('svg',{viewBox:'0 0 60 35','aria-hidden':'true'});['#ed555c','#ed9b3c','#e9d64b','#66b876','#4c92d8','#a967b8'].forEach((c,i)=>s.append(svgEl('path',{d:'M'+(6+i*3)+' 30V'+(5+i*3)+'H'+(54-i*3)+'V30',stroke:c,'stroke-width':3,fill:'none'})));e.append(s)}
else e.append(icon(p.kind));
target.append(e)}
tick(target);return clean}
function tick(target){const d=new Date(),s=d.toLocaleTimeString('en-GB',{hour:'2-digit',minute:'2-digit',hour12:false});for(const g of target.querySelectorAll('.tlp-digits')){g.replaceChildren();for(const [value,y] of [[s.slice(0,2),8],[':',76],[s.slice(3),91]]){const t=svgEl('text',{x:16,y:0,'text-anchor':'middle','font-family':'Arial,sans-serif','font-size':21,transform:'translate(0 '+y+') scale(1 '+(value===':'?1:3.5)+')','dominant-baseline':'hanging'});t.textContent=value;g.append(t)}g.closest('.tlp-clock').setAttribute('aria-label',s)}}
window.TLPLayout={defaultLayout:copy(defaultLayout),validate,render,tick,copy};
})();