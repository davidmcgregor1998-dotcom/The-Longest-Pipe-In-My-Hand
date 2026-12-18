/* Never expose a missing terminal. Retain the same session and recovery behaviour. */
(function(){
function init(){
 const next=document.querySelector('.broadcast-raster'),old=document.querySelector('.broadcast-legacy');
 if(!next||!old)return;
 const imgs=[...next.querySelectorAll('img')];
 function ready(){if(imgs.length===2&&imgs.every(im=>im.complete&&im.naturalWidth>0)){next.hidden=false;old.hidden=true}}
 for(const im of imgs)im.addEventListener('load',ready,{once:true});
 ready();
}
window.TLPBroadcastSkin={init};
})();