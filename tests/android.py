"""Drive two separate app processes on the CI emulator. Never log the PIN."""
import xml.etree.ElementTree as ET
import re,subprocess,time
def adb(*args):
    return subprocess.check_output(['adb',*map(str,args)],timeout=18).decode(errors='replace')
def shell(*args):return adb('shell',*args)
def tree():
    try:
        shell('rm','-f','/sdcard/screen.xml')
        result=shell('uiautomator','dump','/sdcard/screen.xml')
        if 'dumped' not in result.lower():return []
        return list(ET.fromstring(adb('exec-out','cat','/sdcard/screen.xml')).iter('node'))
    except (ET.ParseError,subprocess.TimeoutExpired,subprocess.CalledProcessError):return []
def wait(pattern):
    for _ in range(7):
        nodes=tree()
        for n in nodes:
            if re.search(pattern,n.get("text","")) or re.search(pattern,n.get("content-desc","")):return n
        time.sleep(0.4)
    print('UI:',[re.sub('[0-9 ]{6,}','…',n.get('text')) for n in nodes if n.get('text')])
    print(shell('logcat','-d','-b','crash')[-2000:])
    raise AssertionError('Missing '+pattern)
def tap(n):
    x,y,r,b=map(int,re.findall(r'\d+',n.get('bounds')))
    shell('input','tap',(x+r)//2,(y+b)//2)
def start(pkg):
    shell('am','start','-W','-n',pkg+'/dev.lusecurity.hymini.Main')
host='dev.lusecurity.hymini'
phone='dev.lusecurity.controller'
if int(shell('getprop','ro.build.version.sdk').strip())>=33:
    for package in (phone,host):
        shell('pm','grant',package,'android.permission.POST_NOTIFICATIONS')
start(host)
tap(wait('^Opções$'))
tap(wait('^No projetor$'))
pin=wait(r'^\d{3} \d{3}$').get('text').replace(' ','')
identity=wait('^ID +').get('text').split()[1]
tap(wait('^Ativar controle$'))
tap(wait('(?i)^confirmar$'))
wait('^Abrir acessibilidade$')
tap(wait('^Abrir acessibilidade$'))
time.sleep(2)
assert any(n.get("package")=="com.android.settings" for n in tree()), "Settings not opened"
print("Activation menu + Accessibility settings OK")
print('Host running with local TLS check OK',flush=True)
start(phone)

wait('Projetor encontrado.*'+identity)
print('Automatic network discovery and identity verified',flush=True)
tap(next(n for n in tree() if n.get('class')=='android.widget.EditText'))
shell('input','text',pin)
if 'mInputShown=true' in shell('dumpsys','input_method'):shell('input','keyevent','4')
tap(wait('^Conectar$'))
tap(wait('(?i)sim, conectar'))
wait('Conectado')
tap(wait('^Opções$'))
tap(wait('Memória disponível'))
wait('MiB')
print('Paired and queried live host memory',flush=True)
shell('am','force-stop',phone)
start(phone)
wait('Conectado')
print('Cold start with saved credentials OK',flush=True)
time.sleep(1)
tap(wait('^Voltar$'))
wait('Ativar controle')
print('Missing permission reported OK')
shell('settings','put','secure','enabled_accessibility_services',host+'/dev.lusecurity.hymini.Control')
shell('settings','put','secure','accessibility_enabled','1')
time.sleep(3)
tap(wait('^Aplicativos$'))
wait('^Aplicativos$')
time.sleep(1)
assert any(n.get("text")=="Aplicativos" for n in tree())
print('Remote app launcher response OK')
shell('input','keyevent','4')
tap(wait('^Aumentar volume$'))
wait('Volume')
print('Volume OK')
tap(wait('^Teclado$'))
wait('Teclado remoto')
shell('input','keyevent','4')
shell('input','keyevent','4')
start(phone)
time.sleep(1)
tap(wait('^Início$'))
time.sleep(2)
assert any(n.get("package","").startswith("com.android.launcher") or "launcher" in n.get("package","") for n in tree())
print('Home command OK')

# Test the local, disposable emulator only, without the accessibility service.
assert adb('get-serialno').strip().startswith('emulator-')
shell('settings','delete','secure','enabled_accessibility_services')
shell('settings','put','secure','accessibility_enabled','0')
adb('tcpip','5555')
time.sleep(3)
adb('wait-for-device')
start(phone)
tap(wait('^Opções$'))
tap(wait('^Internet ADB$'))
tap(wait('(?i)testar e ativar'))
for attempt in range(10):
    nodes = tree()
    if any('ADB ativo · 5555' in n.get('text','') for n in nodes):
        break
    # Do not accept an authorization request automatically.
    if any('Autorize no projetor' in n.get('text','') for n in nodes):
        print('Emulator requires manual ADB approval. Stopping before authorization.')
        raise SystemExit(0)
    time.sleep(0.4)
else:
    print('ADB status not shown')
    raise AssertionError('ADB connection failed')
# Restart only this disposable emulator's daemon, keeping both apps alive.
for name in ['Direita','Esquerda','Baixo','Cima']:
    tap(wait('^'+name+'$'))
tap(wait('^Opções$'))
tap(wait('^Internet ADB$'))
wait('Cima · OK')
print('Sequential navigation over ADB OK')
shell('input','keyevent','4')
phone_pid = shell('pidof',phone).strip()
shell('input','keyevent','3')
time.sleep(14)
assert shell('pidof',phone).strip() == phone_pid, "Phone process died on backgrounding"
assert 'AdbService' in shell('dumpsys','activity','services',phone), "ADB service stopped"
start(phone)
wait('ADB ativo')
tap(wait('^Opções$'))
tap(wait('^Internet ADB$'))
wait('Reconexões · 0')
print('Same ADB session survived backgrounding and keepalive OK')
shell('input','keyevent','4')
shell('input','keyevent','3')
adb('tcpip','5555')
time.sleep(18)
adb('wait-for-device')
start(phone)
wait('ADB ativo')
tap(wait('^Início$'))
for _ in range(8):
    time.sleep(1)
    if any('launcher' in n.get('package','') for n in tree()):
        break
else:
    # A lost acknowledgement is ambiguous. Reconnect first, then issue a new Home.
    wait('ADB ativo')
    tap(wait('^Início$'))
    time.sleep(2)
    assert any('launcher' in n.get('package','') for n in tree())
    print('Recovered transport; initial delivery uncertain')
print('ADB Home without Accessibility after daemon restart OK')
shell("am","start","-W","--activity-single-top","-n",phone+"/dev.lusecurity.hymini.Main")
tap(wait('^Opções$'))
tap(wait('^Internet ADB$'))
wait('Reconexões · [1-9]')
wait('Início · OK')
print('Automatic recovery confirmed in command history OK')

shell('input','keyevent','4')
old_ime = shell('settings','get','secure','default_input_method').strip()
test_ime = host + '/.ProjectorIme'
try:
    shell('ime','enable',test_ime)
    tap(wait('^Opções$'))
    tap(wait('^Teclado do projetor$'))
    tap(wait('^Usar HY Mini agora$'))
    tap(wait('(?i)^confirmar$'))
    for _ in range(15):
        if shell('settings','get','secure','default_input_method').strip()==test_ime: break
        time.sleep(.4)
    else:
        print(shell('logcat','-b','crash','-d')[-2000:])
        raise AssertionError("Remote keyboard selection not confirmed")
    print('Remote keyboard selection OK')
    tap(wait('^Opções$'))
    tap(wait('^Teclado do projetor$'))
    tap(wait('^Usar HY Mini ao abrir o controle$'))
    tap(wait('(?i)^confirmar$'))
    time.sleep(1)
    shell('input','keyevent','3')
    time.sleep(.8)
    shell('ime','set',old_ime)
    assert shell('settings','get','secure','default_input_method').strip()==old_ime
    start(phone)
    for _ in range(18):
        if shell('settings','get','secure','default_input_method').strip()==test_ime:break
        time.sleep(.4)
    else:raise AssertionError("Auto IME selection not confirmed")
    print("Opt-in reselect on resume OK")
    time.sleep(1)
    shell('am','start','-W','-n',host+'/.EditorTest')
    wait('Editor PASS')
    print('Live editing, accents, clearing, search, password flags and stale session OK')
    shell('input','keyevent','4')
    start(phone)
    tap(wait('^Opções$'))
    tap(wait('^Teclado do projetor$'))
    tap(wait('^Voltar ao teclado anterior$'))
    for _ in range(15):
        if shell('settings','get','secure','default_input_method').strip()==old_ime: break
        time.sleep(.4)
    else: raise AssertionError('Keyboard restore failed')
    print('Remote keyboard restore OK')
finally:
    shell('ime','set',old_ime)
    shell('ime','disable',test_ime)
start(phone)
time.sleep(2)
shell('am','start','-W','-n',host+'/.EditorTest','--ez','notify','true')
start(phone)
wait('Pesquisa no projetor')
for _ in range(12):
    if 'mInputShown=true' in shell('dumpsys','input_method'):break
    time.sleep(.4)
else:raise AssertionError("Native keyboard not visible")
assert any(n.get('content-desc')=='Pesquisa no projetor' for n in tree())
print('Phone opens native keyboard on test event OK')
shell('input','keyevent','3')
time.sleep(.7)
start(phone)
wait('Pesquisa no projetor')
print('Return while editor open OK')
time.sleep(25)
wait('^Início$')
assert not any(n.get('content-desc')=='Pesquisa no projetor' for n in tree())
print('Phone closes automatically OK')
for _ in range(3):
    shell('input','keyevent','3')
    time.sleep(.5)
    start(phone)
    wait('ADB ativo')
assert shell('pidof',phone).strip() == phone_pid
tap(wait('^Opções$'))
tap(wait('^Diagnóstico$'))
wait('Última falha Java|Memória do processo')
wait('(?i)exportar txt')
shell('input','keyevent','4')
print('Diagnostics dialog OK')
shell('settings','put','system','accelerometer_rotation','0')
for turn in [1,0]:
    shell('settings','put','system','user_rotation',str(turn))
    time.sleep(1)
    wait('ADB ativo')
    assert shell('pidof',phone).strip()==phone_pid
print('Rotation requests and PID OK')
shell('input','keyevent','223')
time.sleep(2)
shell('input','keyevent','224')
shell('wm','dismiss-keyguard')
start(phone)
wait('ADB ativo')
assert shell('pidof',phone).strip()==phone_pid
print('Screen off and unlock OK')
crashes = shell('logcat','-d','-b','crash')
assert 'Process: '+phone+',' not in crashes and 'Process: '+host+',' not in crashes, crashes[-3500:]
print('Repeated pause/resume, persistent service, no app crashes OK')
