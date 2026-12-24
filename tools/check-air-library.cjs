const {match,draw}=require('../prototype/first-metre/air-library.js');
const assert=require('node:assert/strict');
const rows=Array.from({length:778},(_,number)=>({
 id:String(number),number,date:number%2?'2020-01-01':'2014-02-01',
 label:number<80?'Strong':'Other',title:'Tape '+number,midi:number<97?[1]:[]
}));
const stars=new Set(['0','777']);
assert.equal(match(rows,'','','',stars).length,778);
assert.equal(match(rows,'','2014','',stars).length,389);
assert.equal(match(rows,'Tape 777','','stars',stars)[0].number,777);
assert.equal(match(rows,'','','midi',stars).length,97);
const random=Math.random;
try{
 for(const r of rows){
  Math.random=()=>(r.number+.25)/rows.length;
  assert.equal(draw(rows).id,r.id);
  assert.notEqual(draw(rows,r.id).id,r.id);
 }
}finally{Math.random=random}
console.log('All 778 positions reachable. Favourites, year, MIDI, search and immediate repeat checks passed.');
