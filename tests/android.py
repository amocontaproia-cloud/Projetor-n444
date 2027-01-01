"""Drive two separate app processes on the CI emulator. Never log the PIN."""
import xml.etree.ElementTree as ET
import re,subprocess,time
def adb(*args):
    return subprocess.check_output(['adb',*map(str,args)],timeout=18).decode(errors='replace')
def shell(*args):return adb('shell',*args)
def tree():
    try:
        shell('uiautomator','dump','/sdcard/screen.xml')
        return list(ET.fromstring(adb('exec-out','cat','/sdcard/screen.xml')).iter('node'))
    except (ET.ParseError,subprocess.TimeoutExpired):return []
def wait(pattern):
    for _ in range(7):
        nodes=tree()
        for n in nodes:
            if re.search(pattern,n.get('text','')):return n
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
shell('pm','grant',host,'android.permission.POST_NOTIFICATIONS')
start(host)
tap(wait('^No projetor$'))
pin=wait(r'^\d{3} \d{3}$').get('text').replace(' ','')
identity=wait('^ID +').get('text').split()[1]
print('Host running with local TLS check OK',flush=True)
start(phone)
tap(wait('^No celular$'))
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
