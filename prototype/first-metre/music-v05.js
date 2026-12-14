/* Enable the new score only after all three local raster assets load.
   The old module remains usable if a build omits them. */
(function(){
function init(dispatch,openRoom,stop){
 const group=document.querySelector('.music-raster-set'),old=document.querySelector('.music-legacy-set');
 if(!group||!old)return;
 const imgs=[...group.querySelectorAll('img')];
 function ready(){if(imgs.every(im=>im.complete&&im.naturalWidth>0)){group.hidden=false;old.hidden=true}}
 for(const im of imgs)im.addEventListener('load',ready,{once:true});
 for(const b of group.querySelectorAll('[data-music-target]'))b.addEventListener('click',()=>{
  const target=b.dataset.musicTarget;
  if(target!=='player'&&target!=='recordings')return;
  stop();
  if(window.TLPCapabilities?.music?.includes(target)&&dispatch('openMusic',{target}))return;
  openRoom('Music');
 });
 ready();
}
window.TLPMusicRaster={init};
})();