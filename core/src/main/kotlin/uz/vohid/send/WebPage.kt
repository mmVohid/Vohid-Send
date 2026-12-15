package uz.vohid.send

/** Kompyuter brauzerida ochiladigan sahifa. Tashqi resurs ishlatmaydi. */
internal val WEB_PAGE = """<!doctype html>
<html lang="__LANG__">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Vohid Send</title>
<style>
*{box-sizing:border-box}
:root{color-scheme:light;--bg:#F2F2F7;--card:#FFFFFF;--line:#D1D1D6;--ink:#000000;--mut:#6D6D72;--acc:#0066CC;--on:#FFFFFF;--ctl:#76767B;--sel:#1C1C1E;--selink:#FFFFFF;--soft:#E5F0FB;--good:#1B7F37;--bad:#C9271E}
:root[data-theme=dark]{color-scheme:dark;--bg:#000000;--card:#1C1C1E;--line:#38383A;--ink:#FFFFFF;--mut:#98989F;--acc:#0A84FF;--on:#000000;--ctl:#7C7C80;--sel:#FFFFFF;--selink:#000000;--soft:#10233A;--good:#30D158;--bad:#FF6961}
body{margin:0;min-height:100vh;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Inter,system-ui,sans-serif;color:var(--ink);background:var(--bg)}
main{max-width:980px;margin:0 auto;padding:32px 20px;display:flex;flex-direction:column;gap:16px}
h1{margin:0;font-size:30px}h2{margin:0;font-size:17px}
header{display:flex;gap:10px;align-items:center;flex-wrap:wrap}
header>div{flex:1}
.card{background:var(--card);border-radius:12px;padding:20px;display:flex;flex-direction:column;gap:12px;min-width:0}
.hint{color:var(--mut);font-size:14px;margin:0}
.hint:empty{display:none}
button,.btn{font:inherit;font-weight:600;min-height:46px;padding:0 20px;border-radius:12px;border:0;background:var(--acc);color:var(--on);cursor:pointer;display:inline-flex;align-items:center;justify-content:center;text-decoration:none}
button.ghost,.btn.ghost{background:var(--soft);color:var(--ink)}
button.icon,.btn.icon{min-width:44px;min-height:44px;padding:0;background:transparent;color:var(--acc);flex-shrink:0}
button.danger{background:var(--card);color:var(--bad)}
button:focus-visible,.btn:focus-visible,input:focus-visible,textarea:focus-visible,a:focus-visible{outline:3px solid var(--ink);outline-offset:2px}
#code,textarea{font:inherit;border:1px solid var(--ctl);border-radius:12px;padding:12px 14px;background:var(--card);color:inherit;width:100%}
#code{font-size:28px;letter-spacing:8px;text-align:center}
#app{display:grid;grid-template-columns:minmax(0,1fr);gap:16px;align-items:start}
@media(min-width:760px){#app{grid-template-columns:minmax(0,1fr) minmax(0,1fr)}}
#drop{border:2px dashed var(--acc);border-radius:16px;padding:32px 16px;text-align:center;display:flex;flex-direction:column;align-items:center;gap:12px}
#drop.over{background:var(--soft)}
.row{display:flex;gap:10px;flex-wrap:wrap;align-items:center}
.item{display:flex;gap:12px;align-items:center;border-top:1px solid var(--line);padding-top:10px}
.item .name{flex:1;min-width:0;overflow-wrap:anywhere;white-space:pre-wrap}
.item a:not(.btn){color:var(--acc)}
.sub{display:block;color:var(--mut);font-size:13px}
.ic{width:32px;height:32px;border-radius:8px;display:flex;align-items:center;justify-content:center;color:#fff;flex-shrink:0}
svg{width:20px;height:20px;fill:none;stroke:currentColor;stroke-width:1.8;stroke-linecap:round;stroke-linejoin:round}
progress{width:100%;height:6px;accent-color:var(--acc);display:block}
.pill{display:flex;align-items:center;gap:6px;font-weight:600;color:var(--good)}
.pill::before{content:"";width:9px;height:9px;border-radius:50%;background:currentColor}
.pill.off{color:var(--bad)}
dialog{border:0;border-radius:16px;background:var(--bg);color:var(--ink);width:min(420px,calc(100vw - 32px));padding:18px}
dialog::backdrop{background:rgba(0,0,0,.45)}
.sec{margin:16px 8px 6px;color:var(--mut);font-size:13px;text-transform:uppercase}
.group{background:var(--card);border-radius:12px}
.set{display:flex;gap:12px;align-items:center;min-height:52px;padding:6px 14px}
.set+.set{border-top:1px solid var(--line)}
.set .name{flex:1}
.seg{display:flex;border:1px solid var(--ctl);border-radius:10px;padding:2px}
.seg button{min-height:36px;padding:0 12px;border-radius:7px;background:transparent;color:var(--ink);font-size:14px}
.seg button[aria-pressed=true]{background:var(--sel);color:var(--selink)}
input[type=checkbox]{appearance:none;width:44px;height:26px;border-radius:13px;background:var(--ctl);position:relative;cursor:pointer;margin:0;flex-shrink:0}
input[type=checkbox]::after{content:"";position:absolute;top:3px;left:3px;width:20px;height:20px;border-radius:50%;background:#fff}
input[type=checkbox]:checked{background:#248A3D}
input[type=checkbox]:checked::after{left:21px}
[hidden]{display:none!important}
</style>
</head>
<body>
<main>
<header><div><h1>Vohid Send</h1><p class="hint">__DEVICE__</p></div>
<span class="pill" id="pill" role="status" hidden>Ulangan</span><button type="button" class="danger" id="leave" hidden>Uzish</button><button type="button" class="icon" id="gear" aria-label="Sozlamalar"></button></header>
<form id="login" class="card">
  <h2>Telefondagi 6 xonali kodni kiriting</h2>
  <input id="code" inputmode="numeric" autocomplete="off" maxlength="6" aria-label="Ulanish kodi" autofocus required>
  <button id="connect">Ulanish</button>
  <div id="matchBox" hidden style="text-align:center"><div id="match" style="font-size:44px;font-weight:700"></div></div>
  <p id="loginStatus" class="hint" role="status"></p>
</form>
<div id="lost" class="card" role="alert" hidden><h2>Telefonga ulanib bo'lmayapti</h2><p class="hint">Telefonda rejim o'chirilgan yoki Wi-Fi uzilgan bo'lishi mumkin. Aloqa tiklansa, sahifa o'zi davom etadi.</p></div>
<div id="gone" class="card" hidden><h2>Ulanish tugadi</h2><p class="hint">Qayta ulanish uchun telefonda "Yoqish"ni bosing va sahifani yangilang.</p></div>
<div id="app" hidden>
  <section class="card">
    <h2>Telefonga yuborish</h2>
    <div id="drop">
      <b>Fayllarni shu yerga sudrab tashlang</b>
      <p class="hint" id="pasteHint">Rasmni Ctrl+V bilan ham qo'yishingiz mumkin</p>
      <div class="row"><button type="button" id="pickFiles">Fayl tanlash</button><button type="button" class="ghost" id="pickFolder">Papka tanlash</button></div>
    </div>
    <input type="file" id="files" multiple hidden><input type="file" id="folder" webkitdirectory hidden>
    <div id="queue" style="display:flex;flex-direction:column;gap:10px"></div>
    <p id="total" class="hint"></p>
    <textarea id="text" rows="3" aria-label="Yuboriladigan matn"></textarea>
    <div class="row"><button type="button" id="sendText">Matnni yuborish</button></div>
    <p id="status" class="hint" role="status"></p>
  </section>
  <section class="card">
    <div class="row" style="justify-content:space-between"><h2>Telefondan kelgan</h2><a class="btn ghost" id="zip" href="/api/zip" hidden>Hammasini ZIP</a></div>
    <p id="empty" class="hint">Telefonda fayl yoki matn qo'shing, shu yerda ko'rinadi.</p>
    <div id="list" style="display:flex;flex-direction:column;gap:10px"></div>
  </section>
</div>
<dialog id="settings" aria-label="Sozlamalar">
  <div class="row" style="justify-content:space-between"><h2>Sozlamalar</h2><button type="button" class="icon" id="close" aria-label="Yopish"></button></div>
  <p class="sec">Ko'rinish</p>
  <div class="group"><div class="set"><span class="name">Mavzu</span><span class="seg"><button type="button" data-theme-pick="auto">Avto</button><button type="button" data-theme-pick="light">Yorug'</button><button type="button" data-theme-pick="dark">Qorong'i</button></span></div></div>
  <p class="sec">Kelgan fayllar</p>
  <div class="group">
    <label class="set"><span class="name">Avto yuklab olish<span class="sub">Kelishi bilan saqlanadi</span></span><input type="checkbox" id="auto"></label>
    <label class="set"><span class="name">Ovozli signal</span><input type="checkbox" id="sound"></label>
  </div>
  <p class="sec">Yuborish</p>
  <div class="group">
    <label class="set"><span class="name">Enter bilan yuborish<span class="sub">O'chiq bo'lsa: Ctrl+Enter</span></span><input type="checkbox" id="enter"></label>
    <label class="set"><span class="name">Ctrl+V bilan rasm yuborish</span><input type="checkbox" id="paste"></label>
  </div>
  <p class="sec">Ulanish</p>
  <div class="group"><div class="set"><span class="name">Telefon</span><span class="hint">__DEVICE__</span></div></div>
</dialog>
</main>
<script>
var EN=document.documentElement.lang==='en';
function tx(uz,en){return EN?en:uz}
var WORDS={
  "Ulangan":"Connected",
  "Uzish":"Disconnect",
  "Sozlamalar":"Settings",
  "Telefondagi 6 xonali kodni kiriting":"Enter the 6-digit code shown on your phone",
  "Ulanish kodi":"Connection code",
  "Ulanish":"Connect",
  "Ulanish tugadi":"Disconnected",
  "Telefonga ulanib bo'lmayapti":"Can't reach the phone",
  "Telefonda rejim o'chirilgan yoki Wi-Fi uzilgan bo'lishi mumkin. Aloqa tiklansa, sahifa o'zi davom etadi.":"It may be turned off on the phone, or Wi-Fi dropped. This page resumes when the connection is back.",
  "Qayta ulanish uchun telefonda \"Yoqish\"ni bosing va sahifani yangilang.":"To reconnect, tap \"Turn on\" on the phone and reload this page.",
  "Telefonga yuborish":"Send to phone",
  "Fayllarni shu yerga sudrab tashlang":"Drag and drop files here",
  "Rasmni Ctrl+V bilan ham qo'yishingiz mumkin":"You can also paste an image with Ctrl+V",
  "Fayl tanlash":"Choose files",
  "Papka tanlash":"Choose folder",
  "Yuboriladigan matn":"Text to send",
  "Matnni yuborish":"Send text",
  "Telefondan kelgan":"From phone",
  "Hammasini ZIP":"Download all (ZIP)",
  "Telefonda fayl yoki matn qo'shing, shu yerda ko'rinadi.":"Add a file or text on the phone and it will appear here.",
  "Yopish":"Close",
  "Ko'rinish":"Appearance",
  "Mavzu":"Theme",
  "Avto":"Auto",
  "Yorug'":"Light",
  "Qorong'i":"Dark",
  "Kelgan fayllar":"Received files",
  "Avto yuklab olish":"Auto download",
  "Kelishi bilan saqlanadi":"Saved as soon as it arrives",
  "Ovozli signal":"Sound",
  "Yuborish":"Sending",
  "Enter bilan yuborish":"Send with Enter",
  "O'chiq bo'lsa: Ctrl+Enter":"When off: Ctrl+Enter",
  "Ctrl+V bilan rasm yuborish":"Send pasted images with Ctrl+V",
  "Telefon":"Phone"};
if(EN){
  var walk=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT),node;
  while((node=walk.nextNode())){var key=node.nodeValue.trim();if(WORDS.hasOwnProperty(key))node.nodeValue=WORDS[key]}
  document.querySelectorAll('[aria-label]').forEach(function(e){var k=e.getAttribute('aria-label');if(WORDS.hasOwnProperty(k))e.setAttribute('aria-label',WORDS[k])});
}
var by=function(id){return document.getElementById(id)};
var H={'X-Vohid':'1'};
var queue=[],current=null,paused=0,free=null,shown=0,rows={},timer=null,total=0,done=0,unread=0,audio=null;
function read(k){try{return localStorage.getItem(k)}catch(e){return null}}
function write(k,v){try{localStorage.setItem(k,v)}catch(e){}}
var prefs={auto:false,sound:true,enter:false,paste:true};
Object.keys(prefs).forEach(function(k){
  var v=read(k);if(v!==null)prefs[k]=v==='1';
  by(k).checked=prefs[k];
  by(k).onchange=function(){prefs[k]=this.checked;write(k,this.checked?'1':'0');hints()};
});
function hints(){
  var key=prefs.enter?'Enter':'Ctrl+Enter';
  by('text').placeholder=tx('Matn yoki havola yozing ('+key+' yuboradi)','Type text or a link ('+key+' sends)');
  by('pasteHint').hidden=!prefs.paste;
}
hints();
var PATHS={gear:'M4 8h9M17 8h3M15 6a2 2 0 1 1 0 4 2 2 0 0 1 0-4zM4 16h3M11 16h9M9 14a2 2 0 1 1 0 4 2 2 0 0 1 0-4z',
  x:'M6 6l12 12M18 6L6 18',down:'M12 4v12M7 11l5 5 5-5M5 20h14',copy:'M9 9h11v11H9zM5 15H4V4h11v1',
  image:'M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4',video:'M3 6h12v12H3zM15 10l6-3v10l-6-3',text:'M5 6h14M5 12h14M5 18h9',file:'M14 3H6v18h12V7zM14 3v4h4'};
function svg(n){return '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="'+PATHS[n]+'"/></svg>'}
function el(tag,cls,text){var e=document.createElement(tag);if(cls)e.className=cls;if(text!==undefined)e.textContent=text;return e}
by('gear').innerHTML=svg('gear');by('close').innerHTML=svg('x');
var media=window.matchMedia('(prefers-color-scheme: dark)'),chosen=read('theme');
function paint(){
  var c=chosen==='dark'||chosen==='light'?chosen:'auto';
  document.documentElement.dataset.theme=c==='auto'?(media.matches?'dark':'light'):c;
  document.querySelectorAll('[data-theme-pick]').forEach(function(b){b.setAttribute('aria-pressed',String(b.dataset.themePick===c))});
}
document.querySelectorAll('[data-theme-pick]').forEach(function(b){b.onclick=function(){chosen=b.dataset.themePick;write('theme',chosen);paint()}});
media.onchange=paint;paint();
by('gear').onclick=function(){by('settings').showModal()};
by('close').onclick=function(){by('settings').close()};
function left(s){return s>=60?Math.floor(s/60)+tx(' daqiqa ',' min ')+s%60+tx(' soniya',' s'):s+tx(' soniya',' s')}
function size(n){return n>=1073741824?(n/1073741824).toFixed(1)+' GB':n>=1048576?(n/1048576).toFixed(1)+' MB':Math.ceil(n/1024)+' KB'}
by('login').onsubmit=function(e){
  e.preventDefault();
  if(by('connect').disabled)return;
  by('connect').disabled=true;
  // Ovoz faqat foydalanuvchi bosishidan keyin yoqiladi
  try{audio=new (window.AudioContext||window.webkitAudioContext)()}catch(x){}
  // Telefonda ham shu son chiqadi: o'z so'rovingizni tasdiqlayotganingiz ko'rinadi
  var number=String(10+crypto.getRandomValues(new Uint8Array(1))[0]%90);
  by('match').textContent=number;by('matchBox').hidden=false;
  by('loginStatus').textContent=tx('Telefonda shu son chiqsa, ruxsat bering','If the phone shows this number, tap Allow');
  fetch('/api/login',{method:'POST',headers:H,body:by('code').value+' '+number}).then(function(r){
    by('matchBox').hidden=true;by('connect').disabled=false;
    if(r.ok){forget();enter();return}
    var m={401:tx("Kod noto'g'ri",'Wrong code'),403:tx('Telefonda ruxsat berilmadi','Denied on the phone'),410:tx('Kod eskirdi, telefondagi yangi kodni yozing','The code expired, enter the new one from the phone'),409:tx('Boshqa kompyuter ulangan','Another computer is connected'),429:tx("Juda ko'p urinish. Telefonda o'chirib, qaytadan yoqing",'Too many attempts. Turn it off and on again on the phone'),504:tx('Telefonda javob berilmadi, qayta urinib ko\'ring','No answer on the phone, try again')};
    by('loginStatus').textContent=m[r.status]||tx("Ulanib bo'lmadi",'Could not connect');
  }).catch(function(){by('matchBox').hidden=true;by('connect').disabled=false;by('loginStatus').textContent=tx("Telefonga ulanib bo'lmadi",'Could not reach the phone')});
};
function enter(){by('login').hidden=true;by('app').hidden=false;by('pill').hidden=false;by('leave').hidden=false;timer=setInterval(refresh,2000);refresh()}
// Sahifa yangilanganda (F5) ulanish saqlanib qoladi
fetch('/api/list').then(function(r){if(r.ok&&by('app').hidden)enter()}).catch(function(){});
// F5 dan keyin avto yuklab olish o'sha fayllarni qayta yuklamasligi uchun
function had(id){try{return (sessionStorage.getItem('got')||'').split(',').indexOf(String(id))>=0}catch(e){return false}}
function got(id){try{sessionStorage.setItem('got',(sessionStorage.getItem('got')||'')+','+id)}catch(e){}}
function forget(){try{sessionStorage.removeItem('got')}catch(e){}}
var misses=0;
function online(ok){misses=ok?0:misses+1;by('lost').hidden=misses<4||!by('gone').hidden;by('pill').textContent=ok?tx('Ulangan','Connected'):tx("Aloqa yo'q",'Offline');by('pill').classList.toggle('off',!ok)}
function finish(){
  clearInterval(timer);queue=[];var job=current;current=null;if(job){clearTimeout(job.timer);if(job.xhr)job.xhr.abort()}
  by('app').hidden=true;by('gone').hidden=false;by('leave').hidden=true;online(false);by('lost').hidden=true;
}
by('leave').onclick=function(){
  if(!confirm(tx("Uzilsinmi? Telefonda ham rejim o'chadi.",'Disconnect? This also turns it off on the phone.')))return;
  fetch('/api/logout',{method:'POST',headers:H}).then(finish,finish);
};
function refresh(){
  var signal=window.AbortSignal&&AbortSignal.timeout?AbortSignal.timeout(8000):undefined;
  fetch('/api/list',{signal:signal}).then(function(r){
    if(r.status===401){finish();return null}
    var f=r.headers.get('X-Free');free=f===null?null:Number(f);
    return r.json();
  }).then(function(items){
    if(!items)return;
    online(true);
    var now={};items.forEach(function(i){now[i.id]=true});
    // Telefonda olib tashlanganlari sahifadan ham yo'qoladi
    Object.keys(rows).forEach(function(id){if(!now[id]){rows[id].remove();delete rows[id]}});
    var fresh=items.filter(function(i){return !rows[i.id]});shown=items.length;
    fresh.forEach(add);
    if(fresh.length)notify(fresh.length);
    by('empty').hidden=shown>0;
    by('zip').hidden=items.filter(function(i){return i.text===undefined}).length<2;
  }).catch(function(){online(false)});
}
function title(){document.title=(unread?'('+unread+') ':'')+'Vohid Send'}
function notify(n){
  if(document.hidden){unread+=n;title()}
  if(prefs.sound&&audio){
    var o=audio.createOscillator(),g=audio.createGain();
    o.frequency.value=880;g.gain.value=0.06;o.connect(g);g.connect(audio.destination);o.start();o.stop(audio.currentTime+0.15);
  }
}
document.addEventListener('visibilitychange',function(){if(!document.hidden){unread=0;title()}});
function badge(name){
  var x=(name||'').split('.').pop().toLowerCase();
  var k=name===null?['text','#C76A00']:/^(jpg|jpeg|png|gif|webp|heic|bmp)$/.test(x)?['image','#248A3D']:/^(mp4|mkv|mov|avi|webm|3gp)$/.test(x)?['video','#5E5CE6']:['file','#D70015'];
  var b=el('span','ic');b.style.background=k[1];b.innerHTML=svg(k[0]);return b;
}
// Faqat http(s) havolalar bosiladigan bo'ladi, qolgani oddiy matn
function linkify(box,text){
  text.split(/(https?:\/\/[^\s]+)/).forEach(function(part,n){
    if(n%2){var a=el('a',null,part);a.href=part;a.target='_blank';a.rel='noopener noreferrer';box.appendChild(a)}
    else if(part)box.appendChild(document.createTextNode(part));
  });
}
function add(i){
  var row=el('div','item'),label=el('span','name');
  if(i.text!==undefined){
    row.appendChild(badge(null));linkify(label,i.text);row.appendChild(label);
    var b=el('button','icon');b.type='button';b.innerHTML=svg('copy');b.setAttribute('aria-label',tx('Nusxalash','Copy'));b.title=tx('Nusxalash','Copy');
    b.onclick=function(){navigator.clipboard.writeText(i.text).then(function(){by('status').textContent=tx('Nusxalandi','Copied')})};
    row.appendChild(b);
  }else{
    row.appendChild(badge(i.name));label.textContent=i.name;label.appendChild(el('span','sub',size(i.size)));row.appendChild(label);
    var a=el('a','btn icon');a.href='/api/file?id='+i.id;a.innerHTML=svg('down');a.setAttribute('aria-label',tx('Yuklab olish: ','Download: ')+i.name);a.title=tx('Yuklab olish','Download');
    row.appendChild(a); // "download" atributi yo'q: o'z sertifikatimizda Chrome uni bekor qiladi
    if(prefs.auto&&!had(i.id))setTimeout(function(){if(row.isConnected){got(i.id);a.click()}},400*(i.id%10));
  }
  rows[i.id]=row;by('list').appendChild(row);
}
function count(){by('total').textContent=total>1?tx(total+' fayldan '+done+' tasi tayyor',done+' of '+total+' files done'):''}
function enqueue(list){
  if(!current&&!queue.length&&!paused){by('queue').textContent='';total=0;done=0}
  Array.prototype.forEach.call(list,function(f){
    var name=f.webkitRelativePath||f.name;
    var row=el('div','item'),label=el('span','name',name),state=el('span','sub',tx('Navbatda','Queued')),bar=el('progress');
    bar.max=100;bar.value=0;bar.hidden=true;label.appendChild(state);label.appendChild(bar);
    var cancel=el('button','icon');cancel.type='button';cancel.innerHTML=svg('x');cancel.setAttribute('aria-label',tx('Bekor qilish: ','Cancel: ')+name);cancel.title=tx('Bekor qilish','Cancel');
    var retry=el('button','ghost',tx('Davom ettirish','Resume'));retry.type='button';retry.hidden=true;
    var job={file:f,name:name,state:state,bar:bar,cancel:cancel,retry:retry,last:0,id:Array.from(crypto.getRandomValues(new Uint32Array(4))).join('-')};
    cancel.onclick=function(){cancelJob(job)};
    retry.onclick=function(){paused--;retry.hidden=true;state.textContent=tx('Navbatda','Queued');queue.push(job);next()};
    row.appendChild(badge(name));row.appendChild(label);row.appendChild(retry);row.appendChild(cancel);by('queue').appendChild(row);
    queue.push(job);total++;
  });
  count();next();
}
function status(job,text){by('status').textContent=text+': '+job.name}
function end(job,text,ok){
  current=null;job.xhr=null;job.bar.hidden=true;job.cancel.hidden=true;
  job.state.textContent=text;status(job,text);
  if(ok)done++;
  count();next();
}
function next(){
  if(current||!queue.length)return;
  var job=queue.shift();
  if(free!==null&&!job.started&&job.file.size>free){
    job.cancel.hidden=true;job.state.textContent=tx("Telefonda joy yetarli emas",'Not enough space on the phone');return next();
  }
  current=job;job.tries=0;
  if(job.started)resume(job);else send(job,0);
}
function send(job,offset){
  var f=job.file,began=Date.now(),x=new XMLHttpRequest(),aborted=false;
  job.started=true;job.xhr=x;job.bar.hidden=false;job.state.textContent=tx('Yuborilmoqda','Sending');
  x.open('POST','/api/upload?name='+encodeURIComponent(job.name)+'&id='+job.id+'&offset='+offset);
  x.setRequestHeader('X-Vohid','1');
  x.upload.onprogress=function(e){
    if(!e.lengthComputable)return;
    var got=offset+e.loaded,p=f.size?Math.floor(got*100/f.size):100,sec=(Date.now()-began)/1000,text=p+'% · '+size(got)+' / '+size(f.size);
    if(sec>0.5){var v=e.loaded/sec;text+=' · '+size(v)+'/s · '+left(Math.ceil((f.size-got)/v))+tx(' qoldi',' left')}
    job.bar.value=p;job.state.textContent=text;
  };
  x.onabort=function(){aborted=true};
  x.onloadend=function(){
    if(aborted||current!==job)return;
    job.xhr=null;
    if(x.status===200)end(job,tx('Yuborildi','Sent'),true);
    else if(x.status===401)finish();
    else if(x.status===410)end(job,tx('Telefonda bekor qilindi','Cancelled on the phone'),false);
    else if(x.status===507)end(job,tx('Telefonda joy yetarli emas','Not enough space on the phone'),false);
    else retryLater(job);
  };
  x.send(offset?f.slice(offset):f);
}
// Aloqa uzilsa telefon qabul qilganini saqlab turadi: o'sha joydan davom etiladi
function retryLater(job){
  if(current!==job)return;
  if(++job.tries>20){
    current=null;paused++;job.bar.hidden=true;job.retry.hidden=false;
    job.state.textContent=tx('Uzilib qoldi','Interrupted');status(job,tx('Uzilib qoldi','Interrupted'));next();return;
  }
  job.state.textContent=tx("Aloqa uzildi, qayta ulanilmoqda...",'Connection lost, reconnecting...');
  job.timer=setTimeout(function(){resume(job)},3000);
}
function resume(job){
  fetch('/api/offset?id='+job.id).then(function(r){
    if(current!==job)return;
    if(r.status===401){finish();return}
    if(!r.ok){retryLater(job);return}
    return r.text().then(function(t){
      if(current!==job)return;
      var n=Number(t);
      if(n===-2){end(job,tx('Telefonda bekor qilindi','Cancelled on the phone'),false);return}
      if(n<0){end(job,tx('Yuborildi','Sent'),true);return}
      if(n>job.last){job.last=n;job.tries=0}
      send(job,n);
    });
  }).catch(function(){retryLater(job)});
}
function cancelJob(job){
  var at=queue.indexOf(job);
  if(at>=0)queue.splice(at,1);
  if(current===job){current=null;clearTimeout(job.timer);if(job.xhr)job.xhr.abort()}
  if(!job.retry.hidden){paused--;job.retry.hidden=true}
  if(job.started)fetch('/api/cancel?id='+job.id,{method:'POST',headers:H}).catch(function(){});
  total--;job.bar.hidden=true;job.cancel.hidden=true;job.state.textContent=tx('Bekor qilindi','Cancelled');status(job,tx('Bekor qilindi','Cancelled'));
  count();next();
}
by('pickFiles').onclick=function(){by('files').click()};
by('pickFolder').onclick=function(){by('folder').click()};
by('files').onchange=by('folder').onchange=function(){enqueue(this.files);this.value=''};
function sendText(){
  var t=by('text').value;if(!t.trim())return;
  fetch('/api/text',{method:'POST',headers:H,body:t}).then(function(r){
    by('status').textContent=r.ok?tx('Matn yuborildi','Text sent'):tx("Matn yuborilmadi (juda uzun bo'lishi mumkin)",'Text not sent (it may be too long)');
    if(r.ok)by('text').value='';
  }).catch(function(){online(false)});
}
by('sendText').onclick=sendText;
by('text').onkeydown=function(e){
  if(e.key!=='Enter'||e.isComposing)return;
  if(e.ctrlKey||e.metaKey||(prefs.enter&&!e.shiftKey)){e.preventDefault();sendText()}
};
var drop=by('drop');
window.ondragover=function(e){e.preventDefault();drop.classList.add('over')};
window.ondragleave=function(){drop.classList.remove('over')};
window.ondrop=function(e){e.preventDefault();drop.classList.remove('over');if(!by('app').hidden)enqueue(e.dataTransfer.files)};
window.onpaste=function(e){if(prefs.paste&&!by('app').hidden&&e.clipboardData.files.length){e.preventDefault();enqueue(e.clipboardData.files)}};
</script>
</body>
</html>
"""
