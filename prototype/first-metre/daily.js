/* Local-first daily functions. No network, no permissions, no user content in Git. */
(function(){
'use strict';
const key='tlp.daily.v1';
const blank=()=>({notes:[],draft:'',items:[],daily:null,morning:true,lastMorning:null});
const day=(d=new Date())=>[d.getFullYear(),String(d.getMonth()+1).padStart(2,'0'),String(d.getDate()).padStart(2,'0')].join('-');
function read(){const raw=localStorage.getItem(key);if(!raw)return blank();const s=JSON.parse(raw);if(!s||!Array.isArray(s.notes)||!Array.isArray(s.items))throw Error('Local data invalid.');return {...blank(),...s}}
function change(fn){const s=read();const result=fn(s);localStorage.setItem(key,JSON.stringify(s));return result}
function addNote(text){if(!text.trim())throw Error('Write something first.');if(text.length>50000)throw Error('Note too long.');return change(s=>{const n={id:Date.now()+'-'+Math.random().toString(36).slice(2,8),at:new Date().toISOString(),text:text.trim()};s.notes.unshift(n);s.draft='';return n})}
function saveDraft(text){if(text.length>50000)throw Error('Draft too long.');change(s=>{s.draft=text})}
function addItem(item){if(!item.title?.trim()||item.title.length>200||!['text','image'].includes(item.kind))throw Error('Invalid item.');if(item.kind==='text'&&(!item.content?.trim()||item.content.length>100000))throw Error('Text must be between 1 and 100,000 characters.');if(item.kind==='image'&&(typeof item.content!=='string'||item.content.length>1400000||!/^data:image\/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$/.test(item.content)))throw Error('Use a PNG, JPEG or WebP under 1 MB.');return change(s=>{const entry={id:Date.now()+'-'+Math.random().toString(36).slice(2,8),title:item.title.trim(),kind:item.kind,content:item.content};s.items.push(entry);return entry})}
function daily(){let s=read(),now=new Date(),today=day(now)+'T'+String(now.getHours()).padStart(2,'0');if(!s.items.length)return null;const old=s.items.find(i=>i.id===s.daily?.id);if(old&&s.daily.date===today)return old;let next=s.items.findIndex(i=>i.id===s.daily?.id)+1;const item=s.items[next%s.items.length];change(v=>{v.daily={date:today,id:item.id}});return item}
function morningDue(d=new Date()){const s=read();return !!s.morning&&s.lastMorning!==day(d)&&d.getHours()>=4&&d.getHours()<12}
function markMorning(d=new Date()){change(s=>{s.lastMorning=day(d)})}
function setMorning(enabled){change(s=>{s.morning=!!enabled})}
function el(tag,text,cls){const e=document.createElement(tag);if(text!=null)e.textContent=text;if(cls)e.className=cls;return e}
function btn(text,fn){const b=el('button',text);b.type='button';b.onclick=fn;return b}
function status(parent){const n=el('p','','daily-status');n.setAttribute('role','status');parent.append(n);return n}
function attempt(n,fn){try{fn()}catch(e){n.textContent=e.message||'Local storage unavailable.'}}
function download(filename,data){const url=URL.createObjectURL(new Blob([data],{type:'application/json'})),a=el('a');a.href=url;a.download=filename;a.click();setTimeout(()=>URL.revokeObjectURL(url),1500)}
function display(parent,item){if(!item){parent.append(el('p','Your wallet is empty. Add something beautiful in the archive.'));return}parent.append(el('h2',item.title));if(item.kind==='text')parent.append(el('div',item.content,'daily-reading'));else{const im=el('img');im.src=item.content;im.alt=item.title;im.className='art';parent.append(im)}}
function viewer(parent,item,onChange){
 const page=el('div'),nav=el('div',null,'actions');
 const n=status(parent);
 function move(step){
  attempt(n,()=>{
   item=change(state=>{
    const i=state.items.findIndex(entry=>entry.id===item.id);
    if(i<0)throw Error('Item no longer available');
    const target=state.items[(i+step+state.items.length)%state.items.length];
    const now=new Date();
    state.daily={date:day(now)+'T'+String(now.getHours()).padStart(2,'0'),id:target.id};
    return target;
   });
   page.replaceChildren();display(page,item);onChange();
  });
 }
 if(read().items.length>1)nav.append(btn('← Previous',()=>move(-1)),btn('Next →',()=>move(1)));
 display(page,item);parent.append(nav,page);
}
function noteView(parent){const t=el('textarea');t.setAttribute('aria-label','New note');t.maxLength=50000;parent.append(t);const n=status(parent);attempt(n,()=>{t.value=read().draft});t.oninput=()=>attempt(n,()=>saveDraft(t.value));parent.append(btn('Save note',()=>attempt(n,()=>{addNote(t.value);t.value='';n.textContent='Saved.';refresh()})));const list=el('div');parent.append(list);function refresh(){attempt(n,()=>{const s=read();list.replaceChildren(el('h2','Captured notes'));for(const note of s.notes){const d=el('details');d.append(el('summary',new Date(note.at).toLocaleString()+' · '+note.text.slice(0,45)),el('div',note.text,'daily-reading'));list.append(d)}list.append(btn('Export notes',()=>attempt(n,()=>download('tlp-notes.json',JSON.stringify(read().notes,null,2)))))})}refresh();requestAnimationFrame(()=>{if(t.isConnected)t.focus()})}
function archiveView(parent,onUpdate,openMorning){const n=status(parent);const list=el('div');const title=el('input');title.placeholder='Title';title.maxLength=200;title.setAttribute('aria-label','Title');const text=el('textarea');text.placeholder='Poem, passage or reading-list entry';text.maxLength=100000;text.setAttribute('aria-label','Text');parent.append(title,text,btn('Add text',()=>attempt(n,()=>{addItem({title:title.value,kind:'text',content:text.value});title.value='';text.value='';n.textContent='Added.';refresh()})));const file=el('input');file.type='file';file.accept='image/png,image/jpeg,image/webp';file.setAttribute('aria-label','Choose an image');parent.append(file,btn('Add image',()=>{const f=file.files[0];if(!f||f.size>1000000||!/^image\/(png|jpeg|webp)$/.test(f.type)){n.textContent='Choose a PNG/JPEG/WebP under 1 MB.';return}const r=new FileReader();r.onload=()=>attempt(n,()=>{addItem({title:title.value||f.name,kind:'image',content:r.result});title.value='';file.value='';n.textContent='Added.';refresh()});r.onerror=()=>n.textContent='Unable to read image.';r.readAsDataURL(f)}));parent.append(list);const toggle=el('input');toggle.type='checkbox';const label=el('label',' Morning configuration');label.prepend(toggle);parent.append(label,btn('Preview morning',openMorning),btn('Export archive and notes',()=>attempt(n,()=>download('tlp-local-backup.json',JSON.stringify(read(),null,2)))));attempt(n,()=>toggle.checked=read().morning);toggle.onchange=()=>attempt(n,()=>setMorning(toggle.checked));function refresh(){attempt(n,()=>{const s=read();list.replaceChildren(el('h2','Collection'));for(const item of s.items){const d=el('details');d.append(el('summary',item.title));display(d,item);list.append(d)}onUpdate()})}refresh()}
function wallet(target){const w=target.querySelector('.tlp-wallet');if(!w)return;try{const item=daily();if(!item)return;const tab=el('span',null,'tlp-wallet-tab');if(item.kind==='image'){const im=el('img');im.src=item.content;im.alt=item.title;w.replaceChildren(im,tab)}else{const paper=el('span',item.title+'\n\n'+item.content.slice(0,110),'daily-wallet-text');w.replaceChildren(paper,tab)}w.setAttribute('aria-label','Open '+item.title)}catch(e){w.setAttribute('aria-label','Open inspiration (storage unavailable)')}}
function morningView(parent,done,essential){parent.append(el('p','Before the day begins.'),el('h2','Three pages'),el('p','Write three handwritten pages in your notebook. No need to record or prove anything.'),el('h2','Movement'),el('p','If you feel like it, stand, stretch, and notice what you are feeling. Let the body move without forcing it.'),btn('Begin the day',done),btn('Skip for now',done));const d=el('div',null,'actions');for(const [label,kind] of [['Write note','notes'],['Record voice','voice'],['Camera','camera'],['Messages','messages'],['Phone','calls']])d.append(btn(label,()=>essential(kind)));parent.append(d)}
window.TLPDaily={read,addNote,saveDraft,addItem,daily,morningDue,markMorning,setMorning,noteView,archiveView,wallet,morningView,display,viewer,day};
})();