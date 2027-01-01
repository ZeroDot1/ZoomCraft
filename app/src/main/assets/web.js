/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
// ES module. Persistent settings and network I/O use asynchronous APIs.
async function openSettings() {
 const memory=new Map();
 let db;
 try {
  db=await new Promise((resolve,reject)=>{
   const request=indexedDB.open('zoomcraft-viewer',1);
   request.onupgradeneeded=()=>request.result.createObjectStore('settings');
   request.onsuccess=()=>resolve(request.result);
   request.onerror=()=>reject(request.error);
   request.onblocked=()=>reject(new Error('Settings database blocked'));
  });
 } catch { /* Persistent storage can be disabled. */ }
 const request=async(mode,operation)=>{
  if(!db)return undefined;
  return await new Promise((resolve,reject)=>{
   const transaction=db.transaction('settings',mode);
   const result=operation(transaction.objectStore('settings'));
   transaction.oncomplete=()=>resolve(result.result);
   transaction.onerror=()=>reject(transaction.error);
   transaction.onabort=()=>reject(transaction.error);
  });
 };
 return {
  async get(key) {
   try { return (await request('readonly',store=>store.get(key)))??memory.get(key); }
   catch { return memory.get(key); }
  },
  async set(key,value) {
   memory.set(key,value);
   try { await request('readwrite',store=>store.put(value,key)); } catch { /* Session fallback. */ }
  }
 };
}
const settingsStore=await openSettings();
const el=id=>document.getElementById(id);
let de=navigator.language.startsWith('de'), state={}, socket, context, timer, online=false;
let pollTimer, pollController, pollGeneration=0, failures=0, pollStopped=false;
let listeningGeneration=0, viewRetry;
const savedLanguage=await settingsStore.get('language');
if(savedLanguage==='de'||savedLanguage==='en')de=savedLanguage==='de';
const tr=(en,german)=>de?german:en;
const filters=[
 [
  "NONE",
  "Original",
  "Original"
 ],
 [
  "INVERT",
  "Invert",
  "Invertiert"
 ],
 [
  "YELLOW_ON_BLACK",
  "Yellow on black",
  "Gelb auf Schwarz"
 ],
 [
  "BLACK_ON_YELLOW",
  "Black on yellow",
  "Schwarz auf Gelb"
 ],
 [
  "BLUE_ON_YELLOW",
  "Blue on yellow",
  "Blau auf Gelb"
 ],
 [
  "YELLOW_ON_BLUE",
  "Yellow on blue",
  "Gelb auf Blau"
 ],
 [
  "GREEN_ON_BLACK",
  "Green on black",
  "Grün auf Schwarz"
 ],
 [
  "RED_ON_BLACK",
  "Red on black",
  "Rot auf Schwarz"
 ],
 [
  "HIGH_CONTRAST_MONO",
  "High contrast",
  "Hoher Kontrast"
 ],
 [
  "WARM_AMBER",
  "Warm amber",
  "Warmton"
 ],
 [
  "EDGE_ENHANCE",
  "Edge enhancement",
  "Kantenverstärkung"
 ],
 [
  "GREYSCALE",
  "Grayscale",
  "Graustufen"
 ],
 [
  "EDGE_COLOR",
  "Colored edges",
  "Farbkanten"
 ],
 [
  "WHITE_ON_BLACK",
  "White on black",
  "Weiß auf Schwarz"
 ],
 [
  "CYAN_INK",
  "Cyan on black",
  "Cyan auf Schwarz"
 ],
 [
  "GOLD_ON_NAVY",
  "Gold on navy",
  "Gold auf Dunkelblau"
 ],
 [
  "SHARPEN",
  "Sharp text",
  "Scharfe Schrift"
 ],
 [
  "SOFT_NEGATIVE",
  "Soft negative",
  "Weiches Negativ"
 ],
 [
  "LIME_ON_BLACK",
  "Lime on black",
  "Limettengrün auf Schwarz"
 ],
 [
  "RED_GREEN_PROTAN",
  "Red–green · protan",
  "Rot-Grün · Protan"
 ],
 [
  "RED_GREEN_DEUTAN",
  "Red–green · deutan",
  "Rot-Grün · Deutan"
 ],
 [
  "BLUE_YELLOW_TRITAN",
  "Blue–yellow · tritan",
  "Blau-Gelb · Tritan"
 ]
];
let magnification=1, panX=0, panY=0, upsideDown=false;
const streamNames={mixed:['video and audio','Bild und Ton'],sound:['audio','Ton'],video:['video','Bild']};
for(const a of document.querySelectorAll('#streams a')){
 a.textContent=a.href;
 const copy=document.createElement('button');
 copy.type='button';
 copy.dataset.en='Copy '+streamNames[a.parentElement.id][0]+' URL';
 copy.dataset.de='Adresse kopieren · '+streamNames[a.parentElement.id][1];
 copy.onclick=async()=>{
  try{
   if(!navigator.clipboard)throw Error('Clipboard requires a secure context');
   await navigator.clipboard.writeText(a.href);
   el('copyStatus').textContent=tr('Address copied','Adresse kopiert');
  }catch{el('copyStatus').textContent=tr('Select the address and copy it manually.','Adresse auswählen und manuell kopieren.')}
 };
 a.after(copy);
}
const menu=el('menu');
document.addEventListener('keydown',async event=>{
 if(event.key==='Escape'&&menu.open){
  menu.open=false;
  menu.querySelector('summary').focus();
  event.preventDefault();
 }
});
document.addEventListener('pointerdown',async event=>{
 if(menu.open&&!menu.contains(event.target))menu.open=false;
});
document.querySelectorAll('nav a').forEach(a=>a.onclick=async event=>{
 event.preventDefault();
 const target=document.getElementById(a.hash.slice(1));
 if(!target)return;
 el('menu').open=false;
 if(target.tagName==='DETAILS')target.open=true;
 target.focus({preventScroll:true});
 target.scrollIntoView({block:'start'});
});
function transform(){
 const view=el('view');
 const width=view.clientWidth, height=view.clientHeight;
 const fit=Math.min(width/(view.naturalWidth||1),height/(view.naturalHeight||1));
 const limitX=Math.max(0,((view.naturalWidth||0)*fit*magnification-width)/2);
 const limitY=Math.max(0,((view.naturalHeight||0)*fit*magnification-height)/2);
 panX=Math.max(-limitX,Math.min(limitX,panX));
 panY=Math.max(-limitY,Math.min(limitY,panY));
 view.style.transform='translate('+panX+'px,'+panY+'px) scale('+magnification+') rotate('+(upsideDown?180:0)+'deg)';
 el('left').disabled=panX>=limitX;
 el('right').disabled=panX<=-limitX;
 el('up').disabled=panY>=limitY;
 el('down').disabled=panY<=-limitY;
}
for(const [id,x,y] of [['left',1,0],['right',-1,0],['up',0,1],['down',0,-1]]){
 el(id).onclick=async()=>{panX+=x*el('view').clientWidth*.25;panY+=y*el('view').clientHeight*.25;transform()};
}
new ResizeObserver(async()=>transform()).observe(el('stage'));
el('invertView').onclick=async()=>{upsideDown=!upsideDown;pressed('invertView',upsideDown);transform()};
function streamStatus(){
 const {video,mic}=state;
 for(const [id,active] of Object.entries({video,sound:mic,mixed:video&&mic})){
  const label=el(id+'State');
  const message=!online?tr('Unknown','Unbekannt'):active && id!=='sound' && !state.cameraReady
    ?tr('Camera unavailable or starting','Kamera startet oder ist nicht verfügbar')
    :active?tr('Active','Aktiv'):tr('Off','Aus');
  if(label.textContent!==message)label.textContent=message;
 }
}
function language(){
 document.documentElement.lang=de?'de':'en';
 for(const item of document.querySelectorAll('[data-aria-de]')){
  item.dataset.ariaEn??=item.getAttribute('aria-label');
  item.setAttribute('aria-label',de?item.dataset.ariaDe:item.dataset.ariaEn);
 }
 el('lang').textContent=tr('Deutsch','English');
 el('lang').lang=tr('de','en');
 for(const item of document.querySelectorAll('[data-de]')){
  item.dataset.en??=item.textContent;
  item.textContent=de?item.dataset.de:item.dataset.en;
 }
 for(const item of document.querySelectorAll('[data-label-de]')){
  item.dataset.labelEn??=item.getAttribute('aria-label');
  item.setAttribute('aria-label',de?item.dataset.labelDe:item.dataset.labelEn);
 }
 el('feedback').textContent='';
 el('copyStatus').textContent='';
 el('zoomName').textContent=state.frozen?tr('Still image zoom','Standbild vergrößern'):'Zoom';
 el('view').alt=tr('Magnified camera image','Vergrößertes Kamerabild');
 el('filter').replaceChildren(...filters.map(([id,en,german])=>new Option(tr(en,german),id)));
 if(state.filter) el('filter').value=state.filter;
 connection(online);
 streamStatus();
}
function connection(ok){
 online=ok;
 const message=ok?tr('Connected','Verbunden'):pollStopped
   ?tr('Connection stopped','Verbindung beendet'):tr('Waiting for phone','Warte auf Smartphone');
 el('reconnect').hidden=!pollStopped;
 if(el('status').textContent!==message) el('status').textContent=message;
}
el('lang').onclick=async()=>{
 de=!de;language();
 await settingsStore.set('language',de?'de':'en');
};
let sizeSaveTimer;
function resize(save=true){
 const value=el('size').value;
 document.documentElement.style.fontSize=value+'%';
 document.documentElement.classList.toggle('large',value>150);
 el('percent').value=Math.round(value)+'%';
 if(save){
  clearTimeout(sizeSaveTimer);
  sizeSaveTimer=setTimeout(async()=>await settingsStore.set('size',value),250);
 }
}
el('size').value=(await settingsStore.get('size'))||100;
el('size').oninput=async()=>resize();
resize(false);language();
let guideSaveTimer;
function updateGuide(save=true){
 const guide=el('readingWindow');
 guide.hidden=!el('guideEnabled').checked||el('view').hidden;
 const height=Number(el('guideHeight').value), position=Number(el('guidePosition').value);
 // Keep the entire window visible at both ends of the position range.
 guide.style.top=(height/2+position*(100-height)/100)+'%';
 guide.style.height=height+'%';
 guide.style.setProperty('--guide-color',el('guideColor').value);
 guide.style.boxShadow=el('guideDim').checked?'0 0 0 200vmax #0009':'none';
 if(save){
  const value={enabled:el('guideEnabled').checked,dim:el('guideDim').checked,position:el('guidePosition').value,
   height:el('guideHeight').value,color:el('guideColor').value};
  clearTimeout(guideSaveTimer);
  guideSaveTimer=setTimeout(async()=>await settingsStore.set('readingGuide',value),250);
 }
}
{
 const saved=(await settingsStore.get('readingGuide'))||{};
 el('guideEnabled').checked=!!saved.enabled;
 el('guideDim').checked=saved.dim!==false;
 if(saved.position!=null)el('guidePosition').value=saved.position;
 if(saved.height!=null)el('guideHeight').value=saved.height;
 if(saved.color)el('guideColor').value=saved.color;
}
for(const id of ['guideEnabled','guideDim','guidePosition','guideHeight','guideColor'])el(id).oninput=async()=>updateGuide();
for(const id of ['guidePosition','guideHeight']){
 for(const [suffix,step] of [['Less',-5],['More',5]]){
  el(id+suffix).onclick=()=>{const input=el(id);input.value=Number(input.value)+step;updateGuide()};
 }
}
updateGuide(false);
const pressed=(id,on)=>el(id).setAttribute('aria-pressed',String(Boolean(on)));
async function stopListening(){
 listeningGeneration++;
 const oldSocket=socket, oldContext=context;
 socket=null;context=null;
 if(oldSocket){
  oldSocket.onclose=oldSocket.onmessage=oldSocket.onopen=null;
  try{oldSocket.close()}catch{/* Already closed. */}
 }
 pressed('listen',false);
 if(oldContext)try{await oldContext.close()}catch{/* Already closed. */}
}
function error(){el('feedback').textContent=tr('Action failed. Check phone and network.','Aktion fehlgeschlagen. Smartphone und Netzwerk prüfen.')}
el('listen').onclick=async()=>{
 if(socket||context){await stopListening();return}
 const generation=++listeningGeneration;
 try{
  const audioContext=new AudioContext();
  context=audioContext;
  await audioContext.resume();
  if(generation!==listeningGeneration||context!==audioContext)return;
  const audioSocket=new WebSocket('ws://'+location.host+'/audio');
  socket=audioSocket;
  audioSocket.binaryType='arraybuffer';
  audioSocket.onopen=async()=>{if(socket===audioSocket)pressed('listen',true)};
  audioSocket.onclose=async()=>{
   if(socket!==audioSocket)return;
   await stopListening();
   if(state.mic)error();
  };
  let next=0;
  audioSocket.onmessage=async event=>{
   if(socket!==audioSocket||context!==audioContext||audioContext.state==='closed'
      ||!(event.data instanceof ArrayBuffer)||!event.data.byteLength||event.data.byteLength>8192||event.data.byteLength%2)return;
   if(next>audioContext.currentTime+.25)return;
   const pcm=new DataView(event.data);
   const buf=audioContext.createBuffer(1,pcm.byteLength/2,state.audioRate||16000);
   const channel=buf.getChannelData(0);
   for(let i=0;i<channel.length;i++)channel[i]=pcm.getInt16(i*2,true)/32768;
   const source=audioContext.createBufferSource();
   source.buffer=buf;source.connect(audioContext.destination);
   if(next<audioContext.currentTime)next=audioContext.currentTime+.06;
   source.start(next);next+=buf.duration;
  };
 }catch{
  if(generation===listeningGeneration){await stopListening();error()}
 }
};
function show(s){
 if(!!state.frozen!==!!s.frozen){
  clearTimeout(timer);
  magnification=1;panX=panY=0;
  el('zoom').max=s.frozen?10:16;
  el('zoom').value=s.frozen?1:s.zoom;
 }
 state=s;
 el('jump').hidden=!s.video;
 for(const id of ['picture','view'])el(id).hidden=!s.video;
 el('idle').hidden=s.video;
 if(s.video&&s.cameraReady&&!el('view').hasAttribute('src')){
  clearTimeout(viewRetry);
  el('view').src='/stream';
 }
 if((!s.video||!s.cameraReady)&&el('view').hasAttribute('src'))el('view').removeAttribute('src');
 el('view').hidden=!s.video||!s.cameraReady;
 updateGuide(false);
 el('permission').hidden=s.allowed;
 el('mic').disabled=!s.allowed;
 el('listen').disabled=!s.mic;
 streamStatus();
 el('none').hidden=s.video||s.mic;
 if(!s.mic&&socket)stopListening();
 for(const id of ['mic','torch','freeze','mirror'])pressed(id,id==='freeze'?s.frozen:id==='mic'?s.micRequested:s[id]);
 for(const id of ['filter','cameraId','layout'])if(document.activeElement!==el(id)&&s[id]!=null)el(id).value=s[id];
 if(!s.frozen&&s.zoom!=null&&document.activeElement!==el('zoom'))el('zoom').value=s.zoom;
 el('factor').value=el('zoom').value+'×';
 el('cameraId').disabled=el('focus').disabled=!!s.frozen;
 el('loadProfile').disabled=!!s.frozen;
 if(s.automaticSharpness!=null)el('automaticSharpness').checked=s.automaticSharpness;
 if(s.noisePreference!=null&&document.activeElement!==el('noisePreference'))el('noisePreference').value=String(s.noisePreference);
 if(s.autoContrast!=null)el('contrast').checked=s.autoContrast;
 if(s.sharpness!=null&&document.activeElement!==el('sharpness'))el('sharpness').value=s.sharpness;
 el('zoomName').textContent=s.frozen?tr('Still image zoom','Standbild vergrößern'):'Zoom';
 el('pan').hidden=!s.frozen;
 transform();
}
function stopPolling(){
 pollGeneration++;
 clearTimeout(pollTimer);
 pollController?.abort();
 pollController=null;
}
function startPolling(){
 stopPolling();
 failures=0;pollStopped=false;
 void poll(pollGeneration);
}
async function poll(generation){
 if(generation!==pollGeneration)return;
 const controller=new AbortController();
 pollController=controller;
 // One deadline covers both the state and camera-list requests.
 const deadline=setTimeout(()=>controller.abort(),4000);
 let delay=1200;
 try{
  const result=await fetch('/state',{signal:controller.signal,cache:'no-store'});
  if([403,404,410].includes(result.status)){failures=6;throw Error('Sharing ended')}
  if(!result.ok)throw Error('State unavailable');
  const s=await result.json();
  if(s.video&&(!online||!el('cameraId').options.length||Date.now()-lastCameraRefresh>10000)){
   const response=await fetch('/cameras',{signal:controller.signal,cache:'no-store'});
   if(!response.ok)throw Error('Camera list unavailable');
   const ids=await response.json();
   if(generation!==pollGeneration)return;
   if(JSON.stringify(ids)!==JSON.stringify([...el('cameraId').options].map(option=>option.value))){
    el('cameraId').replaceChildren(...ids.map(id=>new Option(id,id)));
   }
   lastCameraRefresh=Date.now();
  }
  if(generation!==pollGeneration)return;
  failures=0;connection(true);show(s);
 }catch{
  if(generation!==pollGeneration)return;
  failures++;
  pollStopped=failures>=6;
  connection(false);
  el('listen').disabled=true;
  if(socket)await stopListening();
  streamStatus();
  delay=Math.min(15000,1000*2**Math.min(failures-1,4));
 }finally{
  clearTimeout(deadline);
  if(pollController===controller)pollController=null;
 }
 if(generation===pollGeneration&&!pollStopped)pollTimer=setTimeout(function nextPoll(){void poll(generation)},delay);
}
el('reconnect').onclick=async()=>startPolling();
async function send(id,value){
 if(!online){error();return}
 try{
  const res=await fetch('/control',{method:'POST',body:new URLSearchParams({[id]:value})});
  if(!res.ok)throw Error();
  el('feedback').textContent='';
  if(['torch','mic','freeze'].includes(id)){
   show({...state,[id==='freeze'?'frozen':id==='mic'?'micRequested':id]:value});
  }
 }catch{error()}
}
el('zoom').oninput=async e=>{
 const value=e.target.value;
 el('factor').value=value+'×';
 if(state.frozen){magnification=Number(value);transform();return}
 clearTimeout(timer);timer=setTimeout(async()=>await send('zoom',value),65);
};
for(const id of ['filter','cameraId','layout'])el(id).onchange=async e=>await send(id,e.target.value);
for(const id of ['torch','mic','freeze'])el(id).onclick=async()=>await send(id,!state[id==='freeze'?'frozen':id==='mic'?'micRequested':id]);
el('focus').onclick=async()=>await send('focus','center');
el('loadProfile').onclick=async()=>await send('profile',el('profile').value);
el('automaticSharpness').onchange=async()=>await send('automaticSharpness',el('automaticSharpness').checked);
el('noisePreference').onchange=async()=>await send('noisePreference',el('noisePreference').value);
el('contrast').onchange=async()=>await send('contrast',el('contrast').checked);
let sharpnessTimer;
el('sharpness').oninput=async()=>{
 clearTimeout(sharpnessTimer);
 sharpnessTimer=setTimeout(async()=>await send('sharpness',el('sharpness').value),100);
};
let suppressViewClick=false;
el('view').addEventListener('click',async event=>{
 if(suppressViewClick&&event.detail!==0){suppressViewClick=false;return}
 suppressViewClick=false;
 if(state.frozen||!state.cameraReady)return;
 const image=el('view'), box=image.getBoundingClientRect();
 const scale=Math.min(box.width/image.naturalWidth,box.height/image.naturalHeight);
 if(!Number.isFinite(scale)||scale<=0)return;
 const width=image.naturalWidth*scale,height=image.naturalHeight*scale;
 let x=(event.clientX-box.left-(box.width-width)/2)/width;
 let y=(event.clientY-box.top-(box.height-height)/2)/height;
 if(x<0||x>1||y<0||y>1)return;
 if(upsideDown){x=1-x;y=1-y}
 const coordinate=n=>Math.min(.999,Math.max(0,n)).toFixed(3);
 await send('focus',coordinate(x)+','+coordinate(y));
});
el('rotate').onclick=async()=>await send('rotate',90);
el('mirror').onclick=async()=>await send('mirror','toggle');
el('view').onerror=async()=>{
 clearTimeout(viewRetry);
 viewRetry=setTimeout(async()=>el('view').removeAttribute('src'),1500);
};
el('view').onload=async()=>clearTimeout(viewRetry);
// Keep controls in the tab order even while visually idle.
const stage=el('stage'), controls=el('fullscreenControls'), autoHide=el('autoHideControls');
let controlsTimer, fullscreenActive=false, returnFocus;
autoHide.checked=(await settingsStore.get('autoHideControls'))===true;
function revealControls(){
 clearTimeout(controlsTimer);
 controls.classList.remove('controls-idle');
 if(document.fullscreenElement!==stage||!autoHide.checked)return;
 controlsTimer=setTimeout(()=>{
  if(!controls.contains(document.activeElement))controls.classList.add('controls-idle');
 },3000);
}
autoHide.addEventListener('change',async()=>{
 revealControls();
 await settingsStore.set('autoHideControls',autoHide.checked);
});
stage.addEventListener('pointermove',async()=>{if(document.fullscreenElement===stage)revealControls()});
stage.addEventListener('pointerdown',async event=>{
 if(document.fullscreenElement!==stage)return;
 suppressViewClick=event.target===el('view')&&controls.classList.contains('controls-idle');
 revealControls();
},true);
controls.addEventListener('focusin',async()=>revealControls());
controls.addEventListener('focusout',async()=>revealControls());
document.addEventListener('fullscreenchange',async()=>{
 const wasActive=fullscreenActive;
 fullscreenActive=document.fullscreenElement===stage;
 revealControls();
 if(fullscreenActive){stage.focus({preventScroll:true});return}
 suppressViewClick=false;
 if(wasActive){(returnFocus?.isConnected?returnFocus:el('full')).focus({preventScroll:true});returnFocus=null}
});
document.addEventListener('keydown',async event=>{
 if(event.key==='Escape'&&document.fullscreenElement===stage){
  event.preventDefault();
  try{await document.exitFullscreen()}catch{if(document.fullscreenElement===stage)error()}
 }else if(document.fullscreenElement===stage)revealControls();
});
el('full').onclick=async()=>{
 returnFocus=el('full');
 try{await stage.requestFullscreen()}catch{returnFocus=null;error()}
};
el('exit').onclick=async()=>{try{if(document.fullscreenElement===stage)await document.exitFullscreen()}catch{error()}};
window.addEventListener('pagehide',async()=>{
 clearTimeout(controlsTimer);
 stopPolling();
 clearTimeout(viewRetry);
 el('view').removeAttribute('src');
 await stopListening();
});
window.addEventListener('pageshow',async event=>{if(event.persisted)startPolling()});
let lastCameraRefresh=0;
startPolling();
