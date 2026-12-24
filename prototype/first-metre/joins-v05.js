/* Connect only matching active raster skins. Fallback sections remain untouched.
   The ceremonial cap is decorative and scrolls above the capture-first home anchor. */
(function(){
function init(){
 const pipe=document.querySelector('#pipe'),ground=document.querySelector('#ground');
 const cap=document.querySelector('.tlp-topper'),topJoin=document.querySelector('[data-join="topper-home"]');
 if(!pipe||!ground||!cap||!topJoin)return;
 const music=document.querySelector('.music-raster-set'),orn=document.querySelector('.ornament-raster'),
 letters=document.querySelector('#letters'),gyre=document.querySelector('#gyre-section'),
 organ=document.querySelector('#organ-section'),broadcast=document.querySelector('.broadcast-raster');
 const all=[cap,topJoin,...document.querySelectorAll('.tlp-join:not([data-join="topper-home"])')];
 const nodes=Object.fromEntries(all.filter(el=>el.dataset.join).map(el=>[el.dataset.join,el]));
 const imageReady=el=>{const im=el?.querySelector('img');return !!(im?.complete&&im.naturalWidth>0)};
 const active=el=>!!el&&!el.hidden;
 const photo=(el,cls)=>!!el?.classList.contains(cls);
 const show=(el,yes)=>{if(el&&el.hidden===yes)el.hidden=!yes};
 const join=(name,yes)=>show(nodes[name],yes&&imageReady(nodes[name]));
 let capShown=false;
 function sync(){
  const capReady=imageReady(cap)&&imageReady(topJoin)&&imageReady(ground);
  const first=capReady&&!capShown&&pipe.scrollTop<3;
  show(cap,capReady);show(topJoin,capReady);capShown=capReady;
  if(first)pipe.scrollTo({top:ground.offsetTop,behavior:'auto'});
  join('music-ornament',active(music)&&active(orn));
  join('ornament-letters',active(orn)&&photo(letters,'letters-photo'));
  join('letters-gyre',photo(letters,'letters-photo')&&photo(gyre,'raster-instrument'));
  join('gyre-organ',photo(gyre,'raster-instrument')&&photo(organ,'raster-instrument'));
  join('organ-wire',photo(organ,'raster-instrument')&&active(broadcast));
 }
 for(const el of all)el.querySelector('img')?.addEventListener('load',sync);
 ground.addEventListener('load',sync,true);
 if(window.MutationObserver){
  const observer=new MutationObserver(sync);
  for(const el of [music,orn,letters,gyre,organ,broadcast].filter(Boolean))observer.observe(el,{attributes:true,attributeFilter:['hidden','class']});
  observer.observe(ground,{childList:true,subtree:true});
 }
 sync();
}
window.TLPJoins={init};
})();