import subprocess as S,time,re,os
os.makedirs('kepek',exist_ok=True); n=[0]; log=open('kepek/log.txt','w')
def a(*x):
    r=S.run(['adb',*x],capture_output=True); return r.stdout
def sh(c): return a('shell',c).decode(errors='replace')
def shot(name): n[0]+=1; open(f'kepek/{n[0]:02d}_{name}.png','wb').write(a('exec-out','screencap','-p'))
def dump():
    sh('uiautomator dump --compressed /sdcard/u.xml'); return sh('cat /sdcard/u.xml')
def tap(x,y,w=1.0): sh(f'input tap {int(x)} {int(y)}'); time.sleep(w)
W,H=map(int,re.search(r'(\d+)x(\d+)',sh('wm size')).groups()); D=int(re.search(r'(\d+)',sh('wm density')).group(1))/160
d=lambda v:v*D
def L(*x): print(*x); print(*x,file=log,flush=True)
L(W,H,D)
def alive(t): L(t,'pid',sh('pidof hu.lanna.muse').strip(),'crash:',sh('logcat -d -b crash | grep -A12 "FATAL\\|hu.lanna" | head -40'))
a('install','-g','muse/build/outputs/apk/debug/muse-debug.apk')
sh('appops set hu.lanna.muse SYSTEM_ALERT_WINDOW allow'); sh('settings put global hide_error_dialogs 1'); time.sleep(40); sh('logcat -c')
import http.server,threading,json,base64,io
from PIL import Image,ImageDraw
def png(im):
    b=io.BytesIO(); im.save(b,'PNG'); return base64.b64encode(b.getvalue()).decode()
R='muse/src/main/res/drawable-nodpi/'
sc=Image.new('RGB',(1254,1254))
dr=ImageDraw.Draw(sc)
for y in range(1254): dr.line([(0,y),(1254,y)],fill=(255-y//10,170+y//20,220))
mu=Image.open(R+'muse_happy.webp').convert('RGBA'); sc.paste(mu,(115,150),mu)
IM={'jelenet':('Anna szivárványos partija.png',png(sc),2000),'targy':('Csillagbarát.png',png(Image.open(R+'rutin_alap.webp').convert('RGBA').resize((1024,1024))),3000)}
ON=[]
class Kisz(http.server.BaseHTTPRequestHandler):
    def do_GET(s):
        if 'lista' in s.path: r={'kepek':[{'id':k,'nev':IM[k][0],'ido':IM[k][2]} for k in reversed(ON)]}
        else: r={'adat':IM[s.path.split('kep=')[1]][1]}
        b=json.dumps(r).encode(); s.send_response(200); s.send_header('Content-Length',str(len(b))); s.end_headers(); s.wfile.write(b)
    def log_message(s,*a): pass
threading.Thread(target=http.server.ThreadingHTTPServer(('0.0.0.0',8000),Kisz).serve_forever,daemon=True).start()
def put(name,body):
    open('/tmp/r.xml','w').write('<map>'+body+'</map>'); a('push','/tmp/r.xml','/data/local/tmp/r.xml'); sh('chmod 644 /data/local/tmp/r.xml; run-as hu.lanna.muse mkdir -p shared_prefs; run-as hu.lanna.muse cp /data/local/tmp/r.xml shared_prefs/%s.xml'%name)
put('gyujtes','<int name="stars" value="4"/><int name="apples" value="3"/><int name="regi" value="2"/>')
put('kocka','<int name="mode" value="0"/>')
put('ajandek','<string name="cim">http://10.0.2.2:8000/exec</string>')
START='am start -n hu.lanna.muse/.MainActivity'
by=H-d(98); bx=[W/2+d(86)*(i-1.5) for i in range(4)]
sh(START); time.sleep(14); shot('kek'); alive('kek'); tap(W-d(47),d(73),2); shot('ures'); tap(W-d(43),d(71),1.5)
tap(bx[2],by,2)
def die():
    for fy in (.52,.56,.6,.64): tap(W*.78,H*fy,.1)
die(); time.sleep(8); die(); time.sleep(5.5); shot('dobas'); time.sleep(2.5); shot('nyert'); time.sleep(5); shot('varakozas'); alive('var')
tap(d(33),d(61),2); shot('varakozas_kek')
ON.append('jelenet'); time.sleep(13); shot('megjott'); alive('megjott')
tap(W/2,H*.47,.45); shot('nyilik'); time.sleep(3); shot('kibontva'); tap(W/2,H*.47,1.5); shot('utana')
ON.append('targy'); time.sleep(63); shot('masodik'); tap(W/2,H*.47,4); shot('masodik_nyitva'); tap(W/2,H*.47,1.5)
tap(W-d(47),d(73),2); shot('lada'); alive('lada')
tap(W*.27,d(220),2); shot('nezo'); tap(W/2,H-d(24)-d(98),2.5); shot('odaadva')
tap(W-d(47),d(73),2); tap(W*.73,d(220),2); tap(W/2,H-d(24)-d(98),2.5); shot('odaadva2')
tap(bx[1],by,1.2); shot('tanc'); 
sh('am start -n hu.lanna.muse/.SetupActivity'); time.sleep(3); shot('beallitas'); alive('beall'); sh('input keyevent 4'); time.sleep(4); shot('vissza'); alive('vege')
L(sh('run-as hu.lanna.muse cat shared_prefs/ajandek.xml')); L(sh('run-as hu.lanna.muse ls -l files/ajandek'))
