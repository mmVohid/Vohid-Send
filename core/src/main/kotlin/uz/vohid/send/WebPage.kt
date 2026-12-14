package uz.vohid.send

/** Kompyuter brauzerida ochiladigan sahifa. Tashqi resurs ishlatmaydi. */
internal val WEB_PAGE = """<!doctype html>
<html lang="uz">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Vohid Send</title>
<style>
*{box-sizing:border-box}
body{margin:0;min-height:100vh;font-family:"Segoe UI",Inter,system-ui,sans-serif;color:#17152B;background:linear-gradient(135deg,#DCE7FF,#F0E4FF 55%,#FFE6DA) fixed}
main{max-width:860px;margin:0 auto;padding:32px 20px;display:flex;flex-direction:column;gap:16px}
h1{margin:0;font-size:30px}h2{margin:0;font-size:17px}
.card{background:rgba(255,255,255,.62);border:1px solid #fff;border-radius:24px;padding:20px;display:flex;flex-direction:column;gap:12px}
.hint{color:#4A4766;font-size:14px;margin:0}
button,.btn{font:inherit;font-weight:600;min-height:46px;padding:0 20px;border-radius:14px;border:0;background:#5B34D6;color:#fff;cursor:pointer;display:inline-flex;align-items:center;justify-content:center;text-decoration:none}
button.ghost{background:rgba(91,52,214,.12);color:#3D1FA8}
button:focus-visible,.btn:focus-visible,input:focus-visible,textarea:focus-visible{outline:3px solid #17152B;outline-offset:2px}
input,textarea{font:inherit;border:1px solid #B9B2DD;border-radius:14px;padding:12px 14px;background:#fff;color:inherit;width:100%}
#code{font-size:28px;letter-spacing:8px;text-align:center}
#drop{border:2px dashed #5B34D6;border-radius:24px;padding:36px 16px;text-align:center;display:flex;flex-direction:column;align-items:center;gap:12px}
#drop.over{background:rgba(91,52,214,.14)}
.row{display:flex;gap:10px;flex-wrap:wrap;align-items:center}
.item{display:flex;gap:12px;align-items:center;border-top:1px solid rgba(91,52,214,.18);padding-top:12px}
.item span{flex:1;min-width:0;overflow-wrap:anywhere;white-space:pre-wrap}
progress{width:100%;height:10px;accent-color:#5B34D6}
[hidden]{display:none!important}
</style>
</head>
<body>
<main>
<h1>Vohid Send</h1>
<form id="login" class="card">
  <h2>Telefondagi 6 xonali kodni kiriting</h2>
  <input id="code" inputmode="numeric" autocomplete="off" maxlength="6" aria-label="Ulanish kodi" required>
  <button>Ulanish</button>
  <p id="loginStatus" class="hint" role="status"></p>
</form>
<div id="app" hidden style="display:flex;flex-direction:column;gap:16px">
  <section class="card">
    <h2>Telefonga yuborish</h2>
    <div id="drop">
      <b>Fayllarni shu yerga sudrab tashlang</b>
      <p class="hint">Rasmni Ctrl+V bilan ham qo'yishingiz mumkin</p>
      <div class="row"><button type="button" id="pickFiles">Fayl tanlash</button><button type="button" class="ghost" id="pickFolder">Papka tanlash</button></div>
    </div>
    <input type="file" id="files" multiple hidden><input type="file" id="folder" webkitdirectory hidden>
    <textarea id="text" rows="3" placeholder="Matn yoki havola yozing" aria-label="Yuboriladigan matn"></textarea>
    <div class="row"><button type="button" id="sendText">Matnni yuborish</button></div>
    <progress id="bar" max="100" value="0" hidden></progress>
    <p id="status" class="hint" role="status"></p>
  </section>
  <section class="card">
    <div class="row" style="justify-content:space-between"><h2>Telefondan kelgan</h2><a class="btn" id="zip" href="/api/zip" hidden>Hammasini ZIP qilib olish</a></div>
    <p id="empty" class="hint">Telefonda fayl yoki matn qo'shing, shu yerda ko'rinadi.</p>
    <div id="list" style="display:flex;flex-direction:column;gap:12px"></div>
  </section>
</div>
</main>
<script>
var by=function(id){return document.getElementById(id)};
var H={'X-Vohid':'1'};
var queue=[],sending=false,shown=0,timer=null;
function size(n){return n>=1073741824?(n/1073741824).toFixed(1)+' GB':n>=1048576?(n/1048576).toFixed(1)+' MB':Math.ceil(n/1024)+' KB'}
by('login').onsubmit=function(e){
  e.preventDefault();
  by('loginStatus').textContent='Telefonda ruxsat bering...';
  fetch('/api/login',{method:'POST',headers:H,body:by('code').value}).then(function(r){
    if(r.ok){by('login').hidden=true;by('app').hidden=false;timer=setInterval(refresh,2000);refresh();return}
    var m={401:"Kod noto'g'ri",403:'Telefonda ruxsat berilmadi',409:'Boshqa kompyuter ulangan',429:'Juda ko\'p urinish. Telefonda qaytadan yoqing'};
    by('loginStatus').textContent=m[r.status]||'Ulanib bo\'lmadi';
  }).catch(function(){by('loginStatus').textContent="Telefonga ulanib bo'lmadi"});
};
function refresh(){
  fetch('/api/list').then(function(r){
    if(r.status===401){clearInterval(timer);by('status').textContent='Ulanish tugadi. Sahifani yangilang.';return null}
    return r.json();
  }).then(function(items){
    if(!items)return;
    items.slice(shown).forEach(add);shown=items.length;
    by('empty').hidden=shown>0;
    by('zip').hidden=items.filter(function(i){return i.text===undefined}).length<2;
  }).catch(function(){by('status').textContent='Telefon bilan aloqa uzildi'});
}
function add(i){
  var row=document.createElement('div');row.className='item';
  var label=document.createElement('span');
  label.textContent=i.text!==undefined?i.text:i.name+' · '+size(i.size);
  row.appendChild(label);
  if(i.text!==undefined){
    var b=document.createElement('button');b.type='button';b.className='ghost';b.textContent='Nusxalash';
    b.onclick=function(){navigator.clipboard.writeText(i.text).then(function(){b.textContent='Nusxalandi'})};
    row.appendChild(b);
  }else{
    var a=document.createElement('a');a.className='btn';a.href='/api/file?id='+i.id;a.textContent='Yuklab olish';row.appendChild(a);
  }
  by('list').appendChild(row);
}
function enqueue(list){
  Array.prototype.forEach.call(list,function(f){queue.push(f)});
  next();
}
function next(){
  if(sending||!queue.length)return;
  sending=true;
  var f=queue.shift(),name=f.webkitRelativePath||f.name,x=new XMLHttpRequest();
  by('bar').hidden=false;
  x.open('POST','/api/upload?name='+encodeURIComponent(name));
  x.setRequestHeader('X-Vohid','1');
  x.upload.onprogress=function(e){if(e.lengthComputable){by('bar').value=e.loaded*100/e.total;by('status').textContent=name+' · '+size(e.loaded)+' / '+size(e.total)}};
  x.onloadend=function(){
    sending=false;
    var ok=x.status===200;
    by('status').textContent=(ok?'Yuborildi: ':'Yuborilmadi: ')+name;
    if(!ok)queue=[];
    if(queue.length)next();else by('bar').hidden=true;
  };
  x.send(f);
}
by('pickFiles').onclick=function(){by('files').click()};
by('pickFolder').onclick=function(){by('folder').click()};
by('files').onchange=by('folder').onchange=function(){enqueue(this.files);this.value=''};
by('sendText').onclick=function(){
  var t=by('text').value;if(!t.trim())return;
  fetch('/api/text',{method:'POST',headers:H,body:t}).then(function(r){
    by('status').textContent=r.ok?'Matn yuborildi':'Matn yuborilmadi (juda uzun bo\'lishi mumkin)';
    if(r.ok)by('text').value='';
  });
};
var drop=by('drop');
window.ondragover=function(e){e.preventDefault();drop.classList.add('over')};
window.ondragleave=function(){drop.classList.remove('over')};
window.ondrop=function(e){e.preventDefault();drop.classList.remove('over');if(!by('app').hidden)enqueue(e.dataTransfer.files)};
window.onpaste=function(e){if(!by('app').hidden&&e.clipboardData.files.length){e.preventDefault();enqueue(e.clipboardData.files)}};
</script>
</body>
</html>
"""
