// SPDX-License-Identifier: AGPL-3.0-or-later
// Optional Chrome DevTools Protocol smoke test. Uses only Node's built-in APIs.
import {spawn} from 'node:child_process';
import {mkdtemp,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import assert from 'node:assert/strict';

const url=process.argv[2];
if(!url)throw Error('Pass the loopback fixture URL');
const profile=await mkdtemp(join(tmpdir(),'zoomcraft-chrome-'));
const browser=spawn(process.env.CHROME||'/opt/google/chrome/chrome',[
 '--headless=new','--disable-background-networking','--disable-component-update',
 '--disable-sync','--no-first-run','--no-default-browser-check',
 '--remote-debugging-port=0','--user-data-dir='+profile,'about:blank'
],{stdio:['ignore','ignore','pipe']});
const delay=ms=>new Promise(resolve=>setTimeout(resolve,ms));
let socket;
try{
 let stderr='';
 browser.stderr.on('data',chunk=>stderr+=chunk);
 let endpoint;
 for(let i=0;i<100&&!endpoint;i++){
  endpoint=stderr.match(/DevTools listening on ws:\/\/([^/]+)/)?.[1];
  if(!endpoint)await delay(100);
 }
 if(!endpoint)throw Error('Chrome did not start: '+stderr.slice(-1000));
 const pages=await (await fetch('http://'+endpoint+'/json/list')).json();
 socket=new WebSocket(pages.find(p=>p.type==='page').webSocketDebuggerUrl);
 await new Promise((resolve,reject)=>{socket.onopen=resolve;socket.onerror=reject});
 let id=0;
 const pending=new Map(), errors=[];
 socket.onmessage=event=>{
  const message=JSON.parse(event.data);
  if(message.id){
   const promise=pending.get(message.id);
   if(promise){pending.delete(message.id);message.error?promise.reject(Error(message.error.message)):promise.resolve(message.result)}
  }else if(message.method==='Runtime.exceptionThrown')errors.push(message.params.exceptionDetails.text);
 };
 const command=async(method,params={})=>await new Promise((resolve,reject)=>{
  const n=++id;pending.set(n,{resolve,reject});socket.send(JSON.stringify({id:n,method,params}));
 });
 const evaluate=async(expression,userGesture=false)=>{
  const result=await command('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true,userGesture});
  if(result.exceptionDetails)throw Error(result.exceptionDetails.text+' '+result.exceptionDetails.exception?.description);
  return result.result.value;
 };
 await command('Runtime.enable');
 await command('Page.enable');
 await command('Page.navigate',{url});
 let ready=false;
 for(let i=0;i<100&&!ready;i++){
  await delay(100);
  ready=await evaluate("!!document.querySelector('#filter option') && ['Connected','Verbunden'].includes(document.querySelector('#status')?.textContent)");
 }
 if(!ready)console.error('Viewer diagnostic',await evaluate(`({url:location.href,ready:document.readyState,status:document.querySelector('#status')?.textContent,options:document.querySelector('#filter')?.options.length,body:document.body?.innerText.slice(0,250)})`),errors);
 assert.ok(ready,'viewer initialized and connected');
 const semantics=await evaluate(`({
  toggles:['freeze','torch','mirror','mic','listen','invertView'].every(id=>['true','false'].includes(document.getElementById(id).getAttribute('aria-pressed'))),
  landmarks:[...document.querySelectorAll('nav')].every(nav=>!!nav.getAttribute('aria-label'))
 })`);
 assert.ok(semantics.toggles&&semantics.landmarks,'initial accessibility semantics '+JSON.stringify(semantics));
 const palette=await evaluate(`({
   heading:getComputedStyle(document.querySelector('h1')).color,
   button:getComputedStyle(document.querySelector('#lang')).color,
   link:getComputedStyle(document.querySelector('nav a')).color,
   decoration:getComputedStyle(document.querySelector('nav a')).textDecorationLine
 })`);
 assert.equal(palette.heading,'rgb(255, 255, 255)');
 assert.equal(palette.button,'rgb(255, 255, 255)');
 assert.equal(palette.link,'rgb(186, 255, 0)');
 assert.match(palette.decoration,/underline/);
 for(const width of [320,375,430,768,1280]){
  await command('Emulation.setDeviceMetricsOverride',{width,height:800,deviceScaleFactor:1,mobile:false});
  await delay(150);
  const dimensions=await evaluate("({width:document.documentElement.clientWidth,scroll:document.documentElement.scrollWidth})");
  assert.ok(dimensions.scroll<=dimensions.width+1,JSON.stringify({width,...dimensions}));
  if(width<=375){
   await evaluate("document.querySelector('#menu').open=true");
   const menu=await evaluate("(()=>{const r=document.querySelector('#menu nav').getBoundingClientRect();return {left:r.left,right:r.right,width:r.width}})()");
   assert.ok(menu.left>=0&&menu.right<=width+1&&menu.width>=180,JSON.stringify({width,menu}));
   await evaluate("document.querySelector('#menu').open=false");
  }
 }
 assert.equal(await evaluate("document.querySelector('#filter').options.length"),22);

 // Native fullscreen, keyboard focus, touch reveal and reduced motion.
 await command('Emulation.setEmulatedMedia',{features:[{name:'prefers-reduced-motion',value:'reduce'}]});
 const clickButton=async selector=>{
  const point=await evaluate(`(()=>{const node=document.querySelector('${selector}');node.scrollIntoView({block:'center'});const r=node.getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2}})()`);
  await command('Input.dispatchMouseEvent',{type:'mousePressed',button:'left',clickCount:1,...point});
  await command('Input.dispatchMouseEvent',{type:'mouseReleased',button:'left',clickCount:1,...point});
 };
 await clickButton('#full');
 for(let i=0;i<30&&!(await evaluate("document.fullscreenElement?.id==='stage'"));i++)await delay(100);
 assert.equal(await evaluate("document.fullscreenElement?.id"),'stage','enter fullscreen');
 await evaluate("document.querySelector('#autoHideControls').checked=true;document.querySelector('#autoHideControls').dispatchEvent(new Event('change'));document.querySelector('#stage').focus()");
 await delay(3300);
 assert.equal(await evaluate("getComputedStyle(document.querySelector('#fullscreenControls')).opacity"),'0');
 await evaluate("document.querySelector('#exit').focus()");
 assert.equal(await evaluate("getComputedStyle(document.querySelector('#fullscreenControls')).opacity"),'1','focused controls remain visible');
 assert.equal(await evaluate("parseFloat(getComputedStyle(document.querySelector('#fullscreenControls')).transitionDuration)"),0);
 await evaluate("document.querySelector('#stage').focus()");
 await delay(3300);
 await evaluate(`(()=>{
  const view=document.querySelector('#view');
  window.__focusRequests=0;window.__nativeFetch=window.fetch;
  window.fetch=(url,options)=>{
   if(url==='/control'&&options?.body?.has('focus'))window.__focusRequests++;
   return window.__nativeFetch(url,options);
  };
  view.dispatchEvent(new PointerEvent('pointerdown',{bubbles:true,pointerType:'touch'}));
  view.dispatchEvent(new MouseEvent('click',{bubbles:true,detail:1,clientX:10,clientY:10}));
 })()`);
 assert.equal(await evaluate("window.__focusRequests"),0,'revealing controls must not focus the camera');
 assert.equal(await evaluate("getComputedStyle(document.querySelector('#fullscreenControls')).opacity"),'1');
 await evaluate("document.querySelector('#stage').dispatchEvent(new PointerEvent('pointermove',{bubbles:true}))");
 assert.equal(await evaluate("getComputedStyle(document.querySelector('#fullscreenControls')).opacity"),'1','pointer movement reveals controls');
 await evaluate("window.fetch=window.__nativeFetch;document.querySelector('#autoHideControls').checked=false;document.querySelector('#autoHideControls').dispatchEvent(new Event('change'));document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true}))");
 for(let i=0;i<30&&await evaluate("!!document.fullscreenElement");i++)await delay(100);
 assert.equal(await evaluate("!!document.fullscreenElement"),false,'Escape exits fullscreen');
 for(let i=0;i<30&&!(await evaluate("document.activeElement?.id==='full'"));i++)await delay(100);
 assert.equal(await evaluate("document.activeElement?.id"),'full','restore focus');
 await clickButton('#full');
 for(let i=0;i<30&&!(await evaluate("!!document.fullscreenElement"));i++)await delay(100);
 await evaluate("document.querySelector('#exit').click()");
 for(let i=0;i<30&&await evaluate("!!document.fullscreenElement");i++)await delay(100);
 assert.equal(await evaluate("!!document.fullscreenElement"),false,'exit button');
 await command('Emulation.setEmulatedMedia',{features:[]});

 // A failed state request must not reset the local frozen-image viewport.
 await evaluate("document.querySelector('#freeze').click()");
 for(let i=0;i<30&&!(await evaluate("document.querySelector('#freeze').getAttribute('aria-pressed')==='true'"));i++)await delay(100);
 assert.equal(await evaluate("document.querySelector('#freeze').getAttribute('aria-pressed')"),'true');
 await evaluate("document.querySelector('#zoom').value=4;document.querySelector('#zoom').dispatchEvent(new Event('input'))");
 for(let i=0;i<30&&!(await evaluate("document.querySelector('#view').naturalWidth>0"));i++)await delay(100);
 await evaluate("document.querySelector('#right').click()");
 const viewport=await evaluate("document.querySelector('#view').style.transform");
 await command('Network.enable');
 await command('Network.setBlockedURLs',{urls:[url+'/state']});
 for(let i=0;i<40&&!(await evaluate("['Waiting for phone','Warte auf Smartphone'].includes(document.querySelector('#status').textContent)"));i++)await delay(100);
 assert.equal(await evaluate("['Waiting for phone','Warte auf Smartphone'].includes(document.querySelector('#status').textContent)"),true);
 assert.equal(await evaluate("document.querySelector('#view').style.transform"),viewport);
 await command('Network.setBlockedURLs' ,{urls:[]});
 for(let i=0;i<40&&!(await evaluate("['Connected','Verbunden'].includes(document.querySelector('#status').textContent)"));i++)await delay(100);
 assert.equal(await evaluate("document.querySelector('#zoom').value"),'4');
 assert.equal(await evaluate("document.querySelector('#view').style.transform"),viewport);
 await evaluate("document.querySelector('#freeze').click()");

 await evaluate("document.querySelector('#menu').open=true;document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true}))");
 assert.equal(await evaluate("!document.querySelector('#menu').open&&document.activeElement===document.querySelector('#menu summary')"),true);
 await evaluate("document.querySelector('#menu').open=true;document.querySelector('h1').dispatchEvent(new PointerEvent('pointerdown',{bubbles:true}))");
 assert.equal(await evaluate("document.querySelector('#menu').open"),false);
 await evaluate("document.querySelector('#menu').open=true; document.querySelector('a[href=\"#readingTools\"]').click()");
 assert.equal(await evaluate("document.querySelector('#readingTools').open"),true);
 await evaluate("document.querySelector('#guideEnabled').checked=true; document.querySelector('#guideEnabled').dispatchEvent(new Event('input'))");
 assert.equal(await evaluate("document.querySelector('#readingWindow').hidden"),false);
 for(const [position,top] of [[0,'8%'],[100,'92%']]){
  await evaluate("document.querySelector('#guidePosition').value="+position+";document.querySelector('#guidePosition').dispatchEvent(new Event('input'))");
  assert.equal(await evaluate("document.querySelector('#readingWindow').style.top"),top);
 }

 await evaluate("document.querySelector('#guideDim').checked=false;document.querySelector('#guideDim').dispatchEvent(new Event('input'))");
 assert.equal(await evaluate("document.querySelector('#readingWindow').style.boxShadow"),'none');
 await evaluate("document.querySelector('#guideHeightMore').click()");
 assert.equal(await evaluate("document.querySelector('#guideHeight').value"),'21');
 await evaluate("document.querySelector('#guidePositionLess').click()");
 assert.equal(await evaluate("document.querySelector('#guidePosition').value"),'95');
 await evaluate("if(document.documentElement.lang==='de')document.querySelector('#lang').click(); document.querySelector('#lang').click()");
 assert.equal(await evaluate("document.documentElement.lang"),'de');
 await evaluate("document.querySelector('#mic').click()");
 let muted=false;
 for(let i=0;i<30&&!muted;i++){
  await delay(100);
  muted=await evaluate("document.querySelector('#mic').getAttribute('aria-pressed')==='false'");
 }
 assert.ok(muted,'microphone control responds');
 // Reading preferences survive a page reload without changing shared media.
 await delay(400);
 await command('Page.reload');
 for(let i=0;i<60&&!(await evaluate("document.querySelector('#guideDim')?.checked===false && document.querySelector('#guideHeight')?.value==='21'"));i++)await delay(100);
 assert.equal(await evaluate("document.querySelector('#guideEnabled').checked && !document.querySelector('#guideDim').checked && document.querySelector('#guideHeight').value==='21'"),true);
 // Exercise retry policy and lifecycle with deterministic network responses.
 await command('Page.addScriptToEvaluateOnNewDocument',{source:`
  const nativeFetch=window.fetch.bind(window), nativeTimeout=window.setTimeout.bind(window);
  const test=window.__pollTest={mode:'fail',delays:[],requests:0,aborts:0,sockets:0};
  window.setTimeout=(fn,ms,...args)=>{
   if(fn.name==='nextPoll'){test.delays.push(ms);return nativeTimeout(fn,5,...args)}
   return nativeTimeout(fn,ms,...args);
  };
  window.fetch=(url,options)=>{
   if(url==='/state'){
    test.requests++;
    if(test.mode==='fail')return Promise.reject(Error('offline'));
    if(test.mode==='stop')return Promise.resolve(new Response('',{status:410}));
    if(test.mode==='pending')return new Promise((resolve,reject)=>{
     options.signal.addEventListener('abort',()=>{test.aborts++;reject(Error('aborted'))},{once:true});
    });
    return Promise.resolve(Response.json({video:true,cameraReady:false,mic:false,micRequested:false,allowed:true,frozen:false,zoom:1}));
   }
   if(url==='/cameras'){
    if(test.mode==='cameraPending')return new Promise((resolve,reject)=>{
     options.signal.addEventListener('abort',()=>{test.aborts++;reject(Error('aborted'))},{once:true});
    });
    return Promise.resolve(Response.json(['0']));
   }
   return nativeFetch(url,options);
  };
  const NativeSocket=window.WebSocket;
  window.WebSocket=class extends NativeSocket{constructor(...args){super(...args);test.sockets++}};
 `});
 await command('Page.reload');
 for(let i=0;i<100&&!(await evaluate("!!window.__pollTest && !document.querySelector('#reconnect').hidden"));i++)await delay(50);
 assert.deepEqual(await evaluate("window.__pollTest.delays"),[1000,2000,4000,8000,15000]);
 assert.equal(await evaluate("window.__pollTest.requests"),6);
 await evaluate("window.__pollTest.mode='ok';document.querySelector('#reconnect').click()");
 for(let i=0;i<60&&!(await evaluate("document.querySelector('#reconnect').hidden && ['Connected','Verbunden'].includes(document.querySelector('#status').textContent)"));i++)await delay(50);
 assert.equal(await evaluate("window.__pollTest.sockets"),0);
 assert.equal(await evaluate("document.querySelector('#mic').getAttribute('aria-pressed')"),'false');
 await evaluate("window.__pollTest.mode='stop'");
 for(let i=0;i<60&&!(await evaluate("!document.querySelector('#reconnect').hidden"));i++)await delay(50);
 assert.equal(await evaluate("!document.querySelector('#reconnect').hidden"),true);
 const stoppedCount=await evaluate("window.__pollTest.requests");
 await delay(50);
 assert.equal(await evaluate("window.__pollTest.requests"),stoppedCount);
 await evaluate("window.__pollTest.mode='pending';document.querySelector('#reconnect').click();window.dispatchEvent(new PageTransitionEvent('pagehide'))");
 assert.equal(await evaluate("window.__pollTest.aborts"),1);
 await delay(50);
 assert.equal(await evaluate("window.__pollTest.requests"),stoppedCount+1);
 await evaluate("window.__pollTest.mode='cameraPending';window.dispatchEvent(new PageTransitionEvent('pageshow',{persisted:true}))");
 await delay(50);
 await evaluate("window.dispatchEvent(new PageTransitionEvent('pagehide'))");
 assert.equal(await evaluate("window.__pollTest.aborts"),2);
 // Invalid and late PCM frames must never reach Web Audio after stopping.
 const audioCheck=await evaluate(`(async()=>{
  let buffers=0;
  window.AudioContext=class {
   state='running';currentTime=0;destination={};
   async resume(){} async close(){this.state='closed'}
   createBuffer(_,length){buffers++;return {duration:.02,getChannelData:()=>new Float32Array(length)}}
   createBufferSource(){return {connect(){},start(){}}}
  };
  window.WebSocket=class {constructor(){window.__audioSocket=this}close(){}};
  const button=document.querySelector('#listen');button.disabled=false;
  await button.onclick();
  const handler=window.__audioSocket.onmessage;
  await handler({data:new ArrayBuffer(0)});
  await handler({data:new ArrayBuffer(3)});
  await handler({data:new ArrayBuffer(640)});
  await button.onclick();
  await handler({data:new ArrayBuffer(640)});
  return buffers;
 })()`);
 assert.equal(audioCheck,1);
 assert.deepEqual(errors,[]);
 console.log('Browser smoke checks passed at 320, 375, 430, 768 and 1280 px');
}finally{
 socket?.close();browser.kill();
 await new Promise(resolve=>browser.once('close',resolve));
 await rm(profile,{recursive:true,force:true});
}
