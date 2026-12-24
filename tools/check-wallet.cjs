const fs=require('node:fs'),assert=require('node:assert/strict'),vm=require('node:vm');
const read=p=>fs.readFileSync('prototype/first-metre/'+p,'utf8');
const store=new Map();
const box={window:{},localStorage:{getItem:k=>store.get(k),setItem:(k,v)=>store.set(k,v)},document:{createElement:tag=>({tag,children:[],setAttribute(){},append(...ls){this.children.push(...ls)},replaceChildren(...ls){this.children=ls}})}};
vm.runInNewContext(read('daily.js'),box);
const d=box.window.TLPDaily;
for(const t of ['A','B','C'])d.addItem({kind:'text',title:t,content:t});
const body=box.document.createElement('div');let count=0;
d.viewer(body,d.daily(),()=>count++);
let [prev,next]=body.children[1].children;
assert.equal(prev.textContent,'← Previous');assert.equal(next.textContent,'Next →');
for(const [b,title] of [[prev,'C'],[next,'A'],[next,'B'],[prev,'A']]){b.onclick();assert.equal(d.daily().title,title)}
assert.equal(count,4);
console.log('Wallet buttons, wrap and reverse passed');
for(let m of read('home-v05.html').matchAll(/<script(?: src="(.*?)")?>([\s\S]*?)<\/script>/g))new vm.Script(m[1]?read(m[1]):m[2]);
console.log('All page scripts parse');
