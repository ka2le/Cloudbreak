"""Task-owned emulator input/captures only; capture-lease.ps1 must be running."""
import subprocess,sys,re,xml.etree.ElementTree as ET
from pathlib import Path
ADB='C:/Users/kallek/AppData/Local/Android/Sdk/platform-tools/adb.exe'
ROOT=Path('.tools/cloudbreak-web-parity')
def adb(*args):
    return subprocess.check_output([ADB,'-s','emulator-5610',*args])
def nodes():
    result=adb('shell','uiautomator','dump','/sdcard/cloudbreak-parity.xml')
    if b'dumped to:' not in result.lower():
        raise RuntimeError('No fresh native hierarchy was available; wait for the UI before capturing')
    return ET.fromstring(adb('shell','cat','/sdcard/cloudbreak-parity.xml'))
def tap(label):
    matches=[n for n in nodes().iter('node') if n.get('text')==label or n.get('content-desc')==label]
    if not matches: raise ValueError(f'No visible native target {label}')
    x,y,xx,yy=map(int,re.findall(r'\d+',matches[0].get('bounds')))
    adb('shell','input','tap',str((x+xx)//2),str((y+yy)//2))
if __name__=='__main__':
    if not (ROOT/'lease-ready').exists() or b'CloudbreakWebParity' not in adb('emu','avd','name'):
        raise RuntimeError('The exclusively leased Cloudbreak task emulator is not running')
    command=sys.argv[1]
    if command=='capture':
        dest=ROOT/'android'/f'{sys.argv[2]}.png';dest.parent.mkdir(exist_ok=True)
        tree=nodes()
        dest.write_bytes(adb('exec-out','screencap','-p'))
        (dest.with_suffix('.xml')).write_bytes(ET.tostring(tree))
        print(dest)
    elif command=='tap':tap(sys.argv[2])
    elif command=='dump':
        for n in nodes().iter('node'):
            if n.get('text') or n.get('content-desc'):print(n.get('text'),n.get('content-desc'),n.get('bounds'))
    elif command=='shell':print(adb('shell',*sys.argv[2:]).decode(errors='replace'))
