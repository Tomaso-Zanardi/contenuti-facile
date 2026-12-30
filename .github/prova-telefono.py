"""Usa l'app firmata su un telefono (vero o virtuale) collegato con adb, come farebbe una persona."""
import re, subprocess, sys, time
import xml.etree.ElementTree as ET

APP = 'it.contenutifacile'

def adb(*a, check=True):
    r = subprocess.run(['adb', *a], capture_output=True, timeout=120)
    if check and r.returncode: sys.exit(f'adb {a}: {r.stderr.decode()[:400]}')
    return r.stdout.decode(errors='replace')

def nodi():
    """Testo e centro di quel che si vede adesso."""
    adb('shell', 'uiautomator', 'dump', '/sdcard/v.xml', check=False)
    try: radice = ET.fromstring(adb('exec-out', 'cat', '/sdcard/v.xml', check=False))
    except ET.ParseError: return []
    out = []
    for n in radice.iter('node'):
        x, y, X, Y = map(int, re.findall(r'\d+', n.get('bounds')))
        out.append((n.get('text') or n.get('content-desc') or '', (x + X) // 2, (y + Y) // 2, n.get('class'), n.get('package')))
    return out

def foto(nome):
    with open(f'prova-{nome}.png', 'wb') as f: f.write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)

def finche(cosa, prova, sec=45):
    fine = time.time() + sec
    while time.time() < fine:
        n = nodi()
        # Il telefono virtuale, appena acceso, a volte blocca la sua schermata iniziale: si chiude. Se si blocca la nostra app, la prova fallisce.
        if any("isn't responding" in t[0] and 'Contenuti' not in t[0] for t in n):
            w = next((t for t in n if t[0] == 'Close app'), None)
            if w: adb('shell', 'input', 'tap', str(w[1]), str(w[2])); time.sleep(3); avvia(); continue
        # Su Android 8 virtuale c'è solo un browser di prova, che si chiude da solo sulle pagine vere: si toglie il suo avviso.
        if any('has stopped' in t[0] and 'Contenuti' not in t[0] for t in n): adb('shell', 'input', 'keyevent', 'BACK'); time.sleep(1); avvia(); continue
        r = prova(n)
        if r: return r
        time.sleep(1)
    foto('errore'); print('visto:', [t[0][:70] for t in n if t[0]])
    print(adb('logcat', '-d', '-b', 'crash')[-3000:]); sys.exit(f'  NO  {cosa}')

def tocca(testo, quale=0, sec=45):
    def trova(n):
        v = [t for t in n if t[0] == testo]
        return v[quale] if v and -len(v) <= quale < len(v) else None
    t = finche(f'tocca {testo!r}', trova, sec); adb('shell', 'input', 'tap', str(t[1]), str(t[2]))

def scrivi(testo):
    t = finche('campo di testo', lambda n: next((t for t in n if t[3] == 'android.widget.EditText'), None))
    adb('shell', 'input', 'tap', str(t[1]), str(t[2])); time.sleep(1); adb('shell', 'input', 'text', testo.replace(' ', '%s')); time.sleep(1)

def c_e(testo): return lambda n: any(testo in t[0] for t in n)
def bene(t): print('  ok ', t, flush=True)
def avvia(): adb('shell', 'am', 'start', '-W', '-n', f'{APP}/.MainActivity')

def fonte(nome, video):
    tocca('+ Aggiungi', 1)
    if video: tocca('Canale YouTube')
    scrivi(nome); tocca('Aggiungi', -1)
    finche(f'{nome} aggiunto', lambda n: n and not any(t[0] == 'Annulla' for t in n) and c_e(nome)(n), 60); bene(f'aggiunto {nome}')

time.sleep(20)  # il telefono virtuale finisce di accendersi
adb('install', sys.argv[1]); adb('logcat', '-b', 'crash', '-c', check=False)
avvia(); finche('prima schermata', c_e('Le tue scelte'), 90); foto('1-inizio'); bene('si installa e si apre')
tocca('+ Aggiungi', 0); scrivi('golf'); tocca('Aggiungi', -1); finche('interesse', lambda n: c_e('golf')(n) and not c_e('Annulla')(n)); bene('aggiunto un interesse')
fonte('Internazionale', False); fonte('Nova Lectio', True); foto('2-scelte')
tocca('Salva'); finche('lista del giorno', lambda n: c_e('Nova Lectio')(n) or c_e('Internazionale')(n) if not c_e('Sto cercando')(n) and not c_e('Salva')(n) else None, 90)
time.sleep(6); foto('3-oggi'); bene('la lista del giorno arriva')
voci = [t for t in nodi() if len(t[0]) > 25 and t[4] == APP]; print('     ', [t[0][:80] for t in voci][:4])
adb('logcat', '-c', check=False); adb('shell', 'input', 'tap', str(voci[0][1]), str(voci[0][2]))
# Android scrive nel suo registro ogni richiesta di aprire un link.
finche('chiede ad Android di aprire il link', lambda n: re.search(r'START u0 \{act=android\.intent\.action\.VIEW dat=https://', adb('logcat', '-d')))
if 'com.android.chrome' in adb('shell', 'pm', 'list', 'packages'): finche('si apre nel browser', lambda n: n and all(t[4] != APP for t in n))
time.sleep(3); foto('4-aperto'); bene('un contenuto si apre fuori')
adb('shell', 'am', 'force-stop', APP); avvia(); finche('riapertura', c_e('Le tue scelte')); assert not c_e('Salva')(nodi()); bene('chiusa e riaperta: le scelte ci sono')
adb('install', '-r', sys.argv[1]); avvia(); finche('dopo aggiornamento', c_e('Le tue scelte')); assert not c_e('Salva')(nodi()); bene('aggiornata: le scelte ci sono')
adb('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0'); adb('shell', 'settings', 'put', 'system', 'user_rotation', '1'); time.sleep(4); finche('girato', lambda n: any(t[4] == APP for t in n)); foto('5-girato'); bene('telefono girato')
guasti = adb('logcat', '-d', '-b', 'crash'); assert APP not in guasti, guasti[-3000:]; bene('nessun blocco')
