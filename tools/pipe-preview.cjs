/* Standalone visual preview, no dependencies. Run from the repo root with Node 18+. */
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const dir = path.join(__dirname, '..', 'prototype', 'first-metre');
const read = file => fs.readFileSync(path.join(dir, file), 'utf8');
const mime = {'.webp':'image/webp','.jpg':'image/jpeg','.svg':'image/svg+xml','.woff2':'font/woff2','.js':'text/javascript'};
const inline = file => 'data:'+mime[path.extname(file)]+';base64,'+fs.readFileSync(path.join(dir,file)).toString('base64');
const land = {};
for(const name of fs.readdirSync(path.join(dir,'assets/land')).filter(n=>n.endsWith('.webp')).sort()){
  land['land/'+name] = inline('assets/land/'+name);
}
for(let n=0;n<3;n++)land['window-'+n+'.webp']=inline('assets/window-'+n+'.webp');
function script(file){
  let js=read(file);
  if(file==='scene-v05.js'){
    js=js.replaceAll('base+ph.src','localPhotos[ph.src]')
      .replace("base+'land/'+p+'-'+l+'.webp'", "localPhotos['land/'+p+'-'+l+'.webp']")
      .replace("base+'land/'+p+'-flat.webp'", "localPhotos['land/'+p+'-flat.webp']");
    if(js.includes('base+'))throw Error('Update dynamic scene paths');
    js='const localPhotos='+JSON.stringify(land)+';\n'+js;
  }
  if(file==='home-layout.js'){
    js=js.replace("base+(options.bodyAsset||'home.webp')","'assets/housing-v05.webp'")
         .replace("base+'view0.webp'","'assets/view0.webp'");
  }
  if(file==='instruments.js')js=js.replace("'gyre-tones-worklet.js'",()=>"'"+inline('gyre-tones-worklet.js')+"'");
  return '<script>'+js+'\n</script>';
}
let html=read('home-v05.html')
 .replace(/<link rel="stylesheet" href="([^"]+)">/g,(_,f)=>'<style>'+read(f)+'</style>')
 .replace(/<script src="([^"]+)"><\/script>/g,(_,f)=>script(f))
 .replaceAll('assets/window-pano.jpg','assets/window-pano-preview.jpg')
 .replace(/(?:assets|fonts)\/[\w.-]+\.(?:webp|jpg|svg|woff2)/g,inline)
 .replace(/<title>.*?<\/title>/,'<title>The Longest Pipe (In My Hand)</title>')
 .replace('</body>', `<script>
document.addEventListener('keydown',event=>{
 if(event.key==='ArrowRight' && !event.repeat && !event.altKey && !event.metaKey && !event.ctrlKey &&
    document.querySelector('#room').hidden) {
    event.preventDefault();
    if(window.TLPScene?.active()) TLPScene.unlock();
    else if(document.querySelector('.window-camera')) TLPWindow.unlock();
 }
});
</script></body>`);
for(const [,s] of html.matchAll(/<script>([\s\S]*?)<\/script>/g))new vm.Script(s);
if(/(?:assets|fonts)\/[\w.-]+\.(?:webp|jpg|svg|woff2)/.test(html))throw Error('Missing asset');
const dest=process.argv[2] || 'TLP-Preview.html';
fs.writeFileSync(dest,html,{flag:'wx'});
console.log(dest, Buffer.byteLength(html)+' bytes');
