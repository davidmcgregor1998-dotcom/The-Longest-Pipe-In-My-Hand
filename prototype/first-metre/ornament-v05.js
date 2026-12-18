/* Keep the former banner and joint if the local art is absent. */
(function(){
 function init(){
  const next=document.querySelector('.ornament-raster'),old=document.querySelector('.ornament-legacy');
  if(!next||!old)return;
  const im=next.querySelector('img');
  function ready(){if(im.complete&&im.naturalWidth>0){next.hidden=false;old.hidden=true}}
  im.addEventListener('load',ready,{once:true});ready();
 }
 window.TLPOrnament={init};
})();