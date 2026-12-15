# Kod almashishi, telefonda bekor qilish, ZIP va eslab qolish. e2e.py'dagi bilan bir xil /tmp/web.jar ishlatiladi.
import os, re, shutil, ssl, subprocess, time, zipfile, http.client
from playwright.sync_api import sync_playwright

shutil.rmtree('/tmp/x', ignore_errors=True); os.makedirs('/tmp/x/out')
subprocess.run('keytool -genkeypair -keyalg EC -alias a -dname CN=Vohid -keystore /tmp/x/k.p12 -storetype PKCS12 '
               '-storepass sinov123 -validity 2', shell=True, check=True, capture_output=True)

def start(**env):
    p = subprocess.Popen(['java', '-cp', '/tmp/web.jar', 'WebServerKt', '/tmp/x/k.p12', '/tmp/x/out'], stdin=subprocess.PIPE,
                         stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, env={**os.environ, **env})
    m = None
    while not m: m = re.match(r'PORT (\d+) CODE (\d+)', p.stdout.readline())
    return p, int(m[1]), m[2]

def login(port, code, cookie=None):
    h = http.client.HTTPSConnection('127.0.0.1', port, context=ssl._create_unverified_context(), timeout=10)
    h.request('POST', '/api/login', body=code + ' 11', headers={'X-Vohid': '1', **({'Cookie': cookie} if cookie else {})})
    r = h.getresponse(); r.read(); h.close()
    return r.status, r.headers.get_all('Set-Cookie') or []

# eski kod ishlamaydi, lekin xato urinish ham hisoblanmaydi
srv, port, old = start(CODE_MS='3000')
time.sleep(3.5)
assert [login(port, old)[0] for _ in range(4)] == [410] * 4
time.sleep(3)
assert login(port, old)[0] == 401
srv.kill()

# eslab qolish: ikkinchi kirishda telefondan so'ralmaydi
srv, port, code = start(TRUST='1')
status, cookies = login(port, code)
assert status == 200 and srv.stdout.readline().startswith('ASK') and any(c.startswith('vd=') for c in cookies)
srv.kill()

# javob berilmasa bloklanmaydi (3 martagacha), rad etilsa darhol bloklanadi
srv, port, code = start(APPROVE='timeout')
assert [login(port, code)[0] for _ in range(4)] == [504, 504, 504, 429]
srv.kill()
srv, port, code = start(APPROVE='deny')
assert [login(port, code)[0] for _ in range(2)] == [403, 429]
srv.kill()

# eslab qolingan kompyuter faqat o'sha manzildan tasdiqsiz kiradi
for at, asked in (('127.0.0.1', False), ('127.0.0.2', True)):
    srv, port, code = start(TRUSTED_AT=at)
    assert login(port, code, 'vd=eski')[0] == 200
    srv.kill()
    assert srv.stdout.read().startswith('ASK') == asked

# F5 dan keyin ulanish saqlanadi; telefonda o'chsa sahifa buni aytadi
with sync_playwright() as pw:
    browser = pw.chromium.launch()
    page = browser.new_context(ignore_https_errors=True).new_page()
    srv, port, code = start()
    page.goto(f'https://127.0.0.1:{port}'); page.fill('#code', code); page.click('#login button')
    page.wait_for_selector('#app', state='visible')
    page.reload(); page.wait_for_selector('#app', state='visible')
    assert page.is_hidden('#login')
    srv.kill(); page.wait_for_selector('#lost', state='visible', timeout=20000)
    browser.close()

# telefonda bekor qilish va ZIP
big = '/tmp/x/big.bin'
open(big, 'wb').write(os.urandom(40_000_000))
with sync_playwright() as pw:
    browser = pw.chromium.launch()
    page = browser.new_context(ignore_https_errors=True, accept_downloads=True).new_page()
    srv, port, code = start(SLOW='1')
    page.goto(f'https://127.0.0.1:{port}'); page.fill('#code', code); page.click('#login button')
    page.wait_for_selector('#app', state='visible')
    page.set_input_files('#files', big); page.wait_for_selector('text=Yuborilmoqda'); time.sleep(2)
    srv.stdin.write('ci\n'); srv.stdin.flush()
    page.wait_for_selector('text=Telefonda bekor qilindi', timeout=40000)
    assert not os.path.exists('/tmp/x/out/big.bin')
    with page.expect_download() as download: page.click('#zip')
    assert len(zipfile.ZipFile(download.value.path()).namelist()) == 2
    # ulashishdan olib tashlash: sahifadan yo'qoladi, boshqalarining id'si o'zgarmaydi
    srv.stdin.write('rm 0\n'); srv.stdin.flush()
    page.wait_for_selector('a[href="/api/file?id=0"]', state='detached')
    assert page.locator('a[href="/api/file?id=1"]').count() == 1
    assert page.request.get(f'https://127.0.0.1:{port}/api/file?id=0').status == 204
    assert page.request.get(f'https://127.0.0.1:{port}/api/file?id=1').text() == 'Salom telefondan'
    srv.stdin.write('rmall\n'); srv.stdin.flush()
    page.wait_for_selector('text=shu yerda', state='visible')
    assert page.locator('#list .item').count() == 0
    srv.kill(); browser.close()
print("QO'SHIMCHA SINOVLAR O'TDI")
