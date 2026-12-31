// SPDX-License-Identifier: AGPL-3.0-or-later
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import vm from 'node:vm';

let draws=0, reads=0, writes=0;
const frames=[];
const canvasContext={
 fillRect(){},fillText(){},drawImage(){draws++},
 getImageData(){reads++;return {data:new Uint8ClampedArray(16)}},
 putImageData(){writes++}
};
const control=()=>({value:'0',style:{},handlers:{},addEventListener(type,fn){this.handlers[type]=fn}});
const size=control(), palette=Object.assign(control(),{add(){},remove(){}}), label=control(), description=control();
size.value='1';
const sample={width:2,height:2,style:{},getContext:()=>canvasContext};
const document={
 documentElement:{lang:'en'},
 querySelector(selector){return ({'#sample':sample,'#size':size,'#palette':palette,
  '#filter-description':description,'output[for="size"]':label})[selector]},
 createElement(){return {getContext:()=>canvasContext}}
};
const filters=JSON.parse((await readFile('docs/demo-filters.js','utf8')).replace('export const demoFilters = ','').trim().replace(/;$/,''));
const context=vm.createContext({document,Uint8ClampedArray,setTimeout,
 requestAnimationFrame:fn=>frames.push(fn),cancelAnimationFrame:()=>{},
 Option:class {},demoFilters:filters});
const source=(await readFile('docs/demo.js','utf8')).replace("import {demoFilters} from './demo-filters.js';",'');
vm.runInContext(source,context);
while(frames.length)await frames.shift()();
palette.value='10';palette.handlers.change();
while(frames.length)await frames.shift()();
assert.equal(reads,1);assert.equal(writes,1);
const before=draws;
for(const value of ['2','3','4']){size.value=value;size.handlers.input()}
while(frames.length)await frames.shift()();
assert.equal(draws,before);assert.equal(reads,1);assert.equal(writes,1);
assert.equal(sample.style.width,'400%');assert.equal(label.value,'4×');
console.log('Website preview rendering checks passed');
