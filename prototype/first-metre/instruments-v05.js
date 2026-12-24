/* Only the visual skin changes. Audio, gestures, lifecycle and the native bridge are unchanged. */
(function(){
const naturalBounds={72:[281,399],71:[402,553],69:[557,708],67:[713,845],65:[850,982],64:[987,1146],62:[1151,1288],60:[1293,1440]};
const sharpCenters={70:555,68:710,66:847,63:1148,61:1291};
const pct=y=>((y-281)/(1440-281)*100)+'%';
function whenReady(im,fn){if(!im)return;let done=false;function ready(){if(done||!im.complete||!im.naturalWidth)return;done=true;fn()}im.addEventListener('load',ready,{once:true});ready()}
function init(){
 const letters=document.querySelector('#letters'),layer=letters?.querySelector('.letters-raster-layer');
 if(layer)whenReady(layer.querySelector('img'),()=>{letters.classList.add('letters-photo');layer.hidden=false});
 for(const id of ['gyre-section','organ-section']){
  const section=document.getElementById(id),im=section?.querySelector('.sound-photo-art');
  whenReady(im,()=>{
   if(id==='organ-section'){
    for(const el of section.querySelectorAll('[data-midi]')){
     const n=Number(el.dataset.midi),b=naturalBounds[n];
     el.style.setProperty('--photo-top',pct(b?b[0]:sharpCenters[n]));
     if(b)el.style.setProperty('--photo-height',((b[1]-b[0])/(1440-281)*100)+'%');
    }
   }
   section.classList.add('raster-instrument');im.hidden=false;
   if(id==='gyre-section'){const c=section.querySelector('canvas');c.width=256;c.height=320}
  });
 }
}
window.TLPVisualV05={init};
})();