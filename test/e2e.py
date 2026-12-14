# Brauzer sinovlari. Avval: kotlinc core/src/main/kotlin/uz/vohid/send/*.kt test/WebServer.kt -include-runtime -d /tmp/web.jar
import subprocess,os,re,shutil,zipfile,hashlib,ssl,socket,time,http.client
from playwright.sync_api import sync_playwright,expect
shutil.rmtree('/tmp/w',ignore_errors=True);os.makedirs('/tmp/w/out')
subprocess.run('keytool -genkeypair -keyalg EC -alias a -dname CN=Vohid -keystore /tmp/w/k.p12 -storetype PKCS12 -storepass sinov123 -validity 2',shell=True,check=True,capture_output=True)
def start():
    p=subprocess.Popen(['java','-cp','/tmp/web.jar','WebServerKt','/tmp/w/k.p12','/tmp/w/out'],stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,text=True)
    m=None
    while not m: m=re.match(r'PORT (\d+) CODE (\d+)',p.stdout.readline())
    return p,f'https://127.0.0.1:{m[1]}',m[2]
big=os.urandom(3_000_000);open('/tmp/w/katta.bin','wb').write(big)
def port(url): return int(url.rsplit(':',1)[1])
def conn(url,source=None):
    x=ssl._create_unverified_context()
    return http.client.HTTPSConnection('127.0.0.1',port(url),context=x,timeout=10,source_address=(source,0) if source else None)
def raw(url,method,path,headers={},body=None,source=None):
    h=conn(url,source)
    try:
        h.putrequest(method,path,skip_accept_encoding=True)
        for k,v in headers.items(): h.putheader(k,v)
        h.endheaders()
        if body: h.send(body.encode())
        return h.getresponse().status
    except (OSError,http.client.HTTPException): return None
    finally: h.close()
with sync_playwright() as pw:
    b=pw.chromium.launch();c=b.new_context(ignore_https_errors=True,accept_downloads=True,viewport={'width':1000,'height':900})
    srv,url,code=start();g=c.new_page();errors=[];g.on('pageerror',lambda e:errors.append(str(e)))
    g.goto(url);assert c.request.get(url+'/api/list').status==401
    assert c.request.post(url+'/api/login',data=code).status==403   # maxsus sarlavhasiz
    g.fill('#code','000000' if code!='000000' else '111111');g.click('#login button');g.wait_for_selector('text=Kod noto\'g\'ri')
    g.fill('#code',code);g.click('#login button');g.wait_for_selector('#app',state='visible');ask=srv.stdout.readline().split();assert ask[0]=='ASK' and ask[1]==g.inner_text('#match') if g.is_visible('#match') else ask[1]==g.evaluate("document.getElementById('match').textContent");g.wait_for_selector('text=salom.txt')
    g.set_input_files('#files','/tmp/w/katta.bin');g.wait_for_selector('text=Yuborildi: katta.bin')
    assert open('/tmp/w/out/katta.bin','rb').read()==big
    g.fill('#text','Salom o‘zbekcha');g.click('#sendText');g.wait_for_selector('text=Matn yuborildi')
    assert open('/tmp/w/out/matn.txt').read()=='Salom o‘zbekcha'
    with g.expect_download() as d: g.locator('a[href="/api/file?id=0"]').click()
    assert open(d.value.path(),'rb').read()==b'Salom telefondan'
    with g.expect_download() as d: g.click('#zip')
    assert len(zipfile.ZipFile(d.value.path()).namelist())==2
    g.set_input_files('#files',['/tmp/w/katta.bin','/tmp/w/k.p12']);g.wait_for_selector('text=2 fayldan 2 tasi tayyor')
    g.screenshot(path='/tmp/w/page.png',full_page=True)
    # sozlamalar
    g.click('#gear');g.click('[data-theme-pick=dark]');assert g.evaluate("document.documentElement.dataset.theme")=='dark'
    g.screenshot(path='/tmp/w/settings.png')
    g.check('#enter');assert g.evaluate("localStorage.getItem('enter')")=='1';g.click('#close')
    # Enter bilan matn va havola
    g.fill('#text','enter sinovi');g.press('#text','Enter');expect(g.locator('#text')).to_have_value('')
    assert open('/tmp/w/out/matn.txt').read()=='enter sinovi'
    g.evaluate("add({id:99,name:'Matn',size:0,text:'mana https://example.com/a <img src=x> javascript:alert(1)'})")
    assert g.locator('#list a[target=_blank]').count()==2 and g.locator('#list img').count()==0
    # bekor qilish: navbatdagi faylni
    g.evaluate("current={abort:function(){}}")
    g.set_input_files('#files','/tmp/w/katta.bin');g.click('[aria-label="Bekor qilish: katta.bin"]:visible')
    assert g.locator('#queue >> text=Bekor qilindi').count()==1
    g.evaluate("current=null")
    # avto yuklab olish
    g.evaluate("prefs.auto=true")
    with g.expect_download() as d: g.evaluate("add({id:0,name:'salom.txt',size:16})")
    assert open(d.value.path(),'rb').read()==b'Salom telefondan'
    g.evaluate("prefs.auto=false")
    g.set_viewport_size({'width':420,'height':800});assert g.evaluate("document.documentElement.scrollWidth<=420")
    g.set_viewport_size({'width':1100,'height':900})
    g.screenshot(path='/tmp/w/dark.png',full_page=True)
    other=b.new_context(ignore_https_errors=True)
    assert other.request.get(url+'/api/list').status==401
    assert other.request.post(url+'/api/login',data=code+' 11',headers={'X-Vohid':'1'}).status==409
    # ulangandan keyin boshqa manzil umuman qabul qilinmaydi
    assert raw(url,'GET','/',source='127.0.0.2') is None
    # joy yetmasa: server 507, sahifa esa yubormaydi
    assert raw(url,'POST','/api/upload?name=ulkan',{'X-Vohid':'1','Cookie':'vs='+c.cookies()[0]['value'],'Content-Length':str(200*1024*1024)})==507
    g.evaluate("free=10");g.set_input_files('#files','/tmp/w/katta.bin');expect(g.locator('#queue')).to_contain_text('joy yetarli emas');g.evaluate("free=null")
    assert c.request.post(url+'/api/upload?name=../../qochish',data=b'x',headers={'X-Vohid':'1'}).status==200
    assert os.path.exists('/tmp/w/out/qochish') and not errors, errors
    g.on('dialog',lambda d:d.accept());g.click('#leave');g.wait_for_selector('#gone',state='visible')
    assert 'uzdi' in srv.stdout.readline()
    srv.kill()
    srv,url,code=start();bad=('000000' if code!='000000' else '111111')+' 11'
    def tryit(ip,data): return raw(url,'POST','/api/login',{'X-Vohid':'1','Content-Length':str(len(data))},data,ip)
    # bitta manzil 3 xatodan keyin bloklanadi, server ishlab turadi
    st=[tryit('127.0.0.1',bad) for _ in range(5)];assert st==[401,401,429,429,429],st
    assert tryit('127.0.0.1',code+' 11')==429 and raw(url,'GET','/',source='127.0.0.3')==200
    # jami 10 xato: server o'chadi
    st=[tryit('127.0.0.%d'%(2+n//3),bad) for n in range(7)]
    assert st[-1]==429 and 'o\'chirildi' in srv.stdout.readline(),st;srv.kill()
    # ulanishni qayta ishlatish
    srv,url,code=start();h=conn(url)
    for _ in range(3):
        h.request('GET','/');r=h.getresponse();r.read();assert r.getheader('Connection')=='keep-alive'
    h.close()
    # bitta manzil ko'p ulanish ocholmaydi, boshqalar esa kira oladi
    hold=[socket.create_connection(('127.0.0.1',port(url)),source_address=('127.0.0.5',0)) for _ in range(30)]
    time.sleep(0.5)
    assert raw(url,'GET','/',source='127.0.0.5') is None and raw(url,'GET','/',source='127.0.0.6')==200
    time.sleep(11)  # sarlavha yubormagan ulanishlar yopiladi
    assert raw(url,'GET','/',source='127.0.0.5')==200
    for x in hold: x.close()
    srv.kill()
    # uzilgan yuklash: yarmi boradi, uziladi, keyin o'sha joydan davom etadi
    def signin():
        srv,url,code=start();h=conn(url);data=code+' 11'
        h.request('POST','/api/login',data,{'X-Vohid':'1'});r=h.getresponse();r.read();assert r.status==200
        ck=r.getheader('Set-Cookie').split(';')[0];h.close();return srv,url,ck
    def req(url,ck,method,path,body=None):
        h=conn(url);h.request(method,path,body,{'X-Vohid':'1','Cookie':ck});r=h.getresponse();d=r.read();h.close();return r.status,d.decode()
    def half(url,ck,q,total,part):
        h=conn(url);h.putrequest('POST','/api/upload?'+q);[h.putheader(k,v) for k,v in {'X-Vohid':'1','Cookie':ck,'Content-Length':str(total)}.items()];h.endheaders();h.send(part);time.sleep(0.5);h.close();time.sleep(0.5)
    srv,url,ck=signin();blob=os.urandom(600000);out='/tmp/w/out'
    half(url,ck,'name=davom.bin&id=a1&offset=0',len(blob),blob[:250000])
    st,n=req(url,ck,'GET','/api/offset?id=a1');assert st==200 and int(n)==250000,(st,n)
    assert req(url,ck,'POST','/api/upload?name=davom.bin&id=a1&offset=100',blob[100:])[0]==409
    assert req(url,ck,'POST','/api/upload?name=davom.bin&id=a1&offset=250000',blob[250000:])[0]==200
    assert open(out+'/davom.bin','rb').read()==blob and req(url,ck,'GET','/api/offset?id=a1')[1]=='-1'
    half(url,ck,'name=bekor.bin&id=b2&offset=0',len(blob),blob[:1000]);assert os.path.exists(out+'/bekor.bin')
    assert req(url,ck,'POST','/api/cancel?id=b2')[0]==200 and not os.path.exists(out+'/bekor.bin')
    half(url,ck,'name=toxtash.bin&id=c3&offset=0',len(blob),blob[:1000])
    req(url,ck,'POST','/api/logout');time.sleep(0.5);assert not os.path.exists(out+'/toxtash.bin');srv.kill()
    # brauzerda: birinchi urinish uzilsa, o'zi qayta yuboradi
    srv,url,code=start();c=b.new_context(ignore_https_errors=True);p=c.new_page();p.goto(url)
    p.fill('#code',code);p.click('#login button');p.wait_for_selector('#app',state='visible')
    seen=[]
    def cut(route):
        seen.append(route.request.url)
        route.abort('connectionreset') if len(seen)==1 else route.continue_()
    p.route('**/api/upload*',cut)
    p.set_input_files('#files','/tmp/w/katta.bin');expect(p.locator('#status')).to_contain_text('Yuborildi: katta.bin',timeout=15000)
    assert len(seen)==2 and open(out+'/katta.bin','rb').read()==open('/tmp/w/katta.bin','rb').read()
    srv.kill()
    # inglizcha sahifa: o'zbekcha matn qolmasligi kerak
    srv=subprocess.Popen(['java','-cp','/tmp/web.jar','WebServerKt','/tmp/w/k.p12','/tmp/w/out','en'],stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,text=True)
    m=re.search(r'PORT (\d+) CODE (\d+)',srv.stdout.readline());c=b.new_context(ignore_https_errors=True);p=c.new_page();errors=[];p.on('pageerror',lambda e:errors.append(str(e)))
    p.goto('https://127.0.0.1:'+m[1]);expect(p.locator('#login')).to_contain_text('Enter the 6-digit code')
    p.fill('#code',m[2]);p.click('#login button');expect(p.locator('#app')).to_be_visible()
    p.set_input_files('#files','/tmp/w/katta.bin');expect(p.locator('#status')).to_contain_text('Sent: katta.bin')
    p.fill('#text','hi');p.click('#sendText');expect(p.locator('#status')).to_contain_text('Text sent')
    p.click('#gear');words=p.inner_text('body')+' '.join(p.eval_on_selector_all('[aria-label],[title],[placeholder]','e=>e.map(x=>(x.getAttribute("aria-label")||"")+" "+(x.title||"")+" "+(x.placeholder||""))'))
    left=re.findall(r"(?i)yubor|telefon(?!a)|sozlama|bekor|yuklab|ulan|qoldi|o'ch|matn|fayl|kelgan|tanla",words.replace('salom.txt','').replace('papka/ikkinchi o‘zbek.txt',''))
    assert not left and not errors,(left,errors,words);srv.kill();b.close()
print('BRAUZER SINOVLARI O\'TDI')
