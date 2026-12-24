/* Raster home skin: physical buttons are artwork; live controls are transparent overlays. */
(function(){
const layout={"version":1,"parts":[{"id":"body","kind":"body","x":0,"y":0,"w":100,"h":100},{"id":"clock","kind":"clock","x":37.1,"y":19.4,"w":10.8,"h":18.8},{"id":"notes","kind":"notes","x":36.1,"y":47.8,"w":12.6,"h":5.5},{"id":"voice","kind":"voice","x":35.9,"y":54,"w":12.6,"h":5.5},{"id":"camera","kind":"camera","x":36.4,"y":59.8,"w":12.6,"h":5.5},{"id":"messages","kind":"messages","x":50.9,"y":25,"w":12.6,"h":5.5},{"id":"calls","kind":"calls","x":50.9,"y":31.5,"w":12.6,"h":5.5},{"id":"wallet","kind":"wallet","x":51.6,"y":43.1,"w":45.2,"h":26.5}]};
const glyphs=['111/101/101/101/101/101/111','010/110/010/010/010/010/111','111/001/001/111/100/100/111','111/001/001/111/001/001/111','101/101/101/111/001/001/001','111/100/100/111/001/001/111','111/100/100/111/101/101/111','111/001/001/010/010/010/010','111/101/101/111/101/101/111','111/101/101/111/001/001/111'];
function tick(target){
 // Hours over minutes, 3x7 bitmap digits on a 9x17 grid; the tall recess stretches them vertically.
 const clock=target.querySelector('.tlp-clock'),canvas=clock?.querySelector('canvas');if(!canvas)return;
 const time=new Date().toLocaleTimeString('en-GB',{hour:'2-digit',minute:'2-digit',hour12:false});
 const g=canvas.getContext('2d');if(!g)return;g.clearRect(0,0,9,17);g.fillStyle='#40403a';
 const put=(ch,x,y)=>{const rows=glyphs[Number(ch)]?.split('/');if(rows)rows.forEach((row,r)=>[...row].forEach((v,i)=>{if(v==='1')g.fillRect(x+i,y+r,1,1)}))};
 put(time[0],1,1);put(time[1],5,1);put(time[3],1,9);put(time[4],5,9);
 clock.setAttribute('aria-label',time)
}
function render(target,input){const clean=TLPLayout.render(target,input,{bodyAsset:'housing-v05.webp'});const clock=target.querySelector('.tlp-clock');const c=document.createElement('canvas');c.width=9;c.height=17;c.setAttribute('aria-hidden','true');clock.replaceChildren(c);tick(target);return clean}
window.TLPHousingV05={layout,render,tick};
})();