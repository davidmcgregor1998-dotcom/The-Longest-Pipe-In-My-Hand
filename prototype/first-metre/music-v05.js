/* Two branches of the music section. Only the homepage captures voice notes. */
(function(){
const services=[['spotify','Spotify'],['bandcamp','Bandcamp'],['nts','NTS'],['soundcloud','SoundCloud']];
function init(dispatch,openRoom,stop){
 const group=document.querySelector('.music-raster-set'),old=document.querySelector('.music-legacy-set');
 if(!group||!old)return;
 const imgs=[...group.querySelectorAll('img')];
 function ready(){if(imgs.every(im=>im.complete&&im.naturalWidth>0)){group.hidden=false;old.hidden=true}}
 for(const im of imgs)im.addEventListener('load',ready,{once:true});
 for(const b of group.querySelectorAll('[data-music-target]'))b.addEventListener('click',()=>{
  const target=b.dataset.musicTarget;
  if(target==='airs'){stop();openRoom('Lost Airs');return}
  if(target!=='listen'&&target!=='make')return;
  stop();openRoom(target==='listen'?'Listening':'Making');
 });
 ready();
}
let making=[];
function makingApps(list){making=Array.isArray(list)?list.filter(a=>a&&typeof a.package==='string'&&typeof a.name==='string'):[];return true}
function chamber(body,mode,dispatch,openRoom,jump){
 const make=mode==='Making',root=document.createElement('div');root.className='music-chamber';
 const status=document.createElement('small');status.setAttribute('aria-live','polite');
 function item(name,kind,fn){const b=document.createElement('button');b.type='button';b.className='music-chamber-key';b.dataset.kind=kind;const mark=document.createElement('span');mark.className='music-chamber-mark';mark.setAttribute('aria-hidden','true');mark.textContent=({spotify:'≋',bandcamp:'▱',nts:'NTS',soundcloud:'▥',gyre:'∿',organ:'♫',listen:'▶',make:'♫',player:'▶',apps:'···'})[kind]||'·';const label=document.createElement('span');label.textContent=name;b.append(mark,label);b.onclick=fn;root.append(b)}
 if(make){
  item('Gyre','gyre',()=>jump('gyre-section'));
  item('Keyboard & drums','organ',()=>jump('organ-section'));
  for(const a of making){item(a.name,'app',()=>{stop0();if(!dispatch('openApp',{package:a.package}))status.textContent=a.name+' opens on the phone.'});const b=root.lastElementChild;if(a.icon&&/^data:image\/png;base64,/.test(a.icon)){const im=document.createElement('img');im.className='making-icon';im.alt='';im.src=a.icon;b.insertBefore(im,b.lastElementChild)}}
  if(!making.length){const n=document.createElement('small');n.textContent='Music apps on the phone appear here. Long-press any app in Apps to add it.';root.append(n)}
 }else if(mode==='Music'){
  item('Listening','listen',()=>openRoom('Listening'));
  item('Making','make',()=>openRoom('Making'));
 }else if(window.TLPPub&&TLPPub.mount(body,services,dispatch,status)){return
 }else{
  for(const [id,name] of services)item(name,id,()=>{
   if(window.TLPCapabilities?.musicServices?.includes(id)&&dispatch('openMusicService',{service:id}))return;
   status.textContent=name+' needs the music-service integration. You can open it from Apps in the meantime.';
  });
  if(!services.every(([id])=>window.TLPCapabilities?.musicServices?.includes(id))){
   item('Chosen music player','player',()=>{if(!window.TLPCapabilities?.music?.includes('player')||!dispatch('openMusic',{target:'player'}))status.textContent='Music player not connected.'});
   item('Apps','apps',()=>openRoom('Apps'));
  }
 }
 root.append(status);body.append(root);
}
function stop0(){try{window.TLPInstruments&&TLPInstruments.stop()}catch(e){}}
window.TLPMusicRaster={init,chamber,makingApps};
})();
