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
def halal(t):
    if not sh('pidof hu.lanna.muse').strip():
        L('MEGHALT',t); L(sh('logcat -d -b all | grep -iE "hu.lanna|lowmemorykiller|lmkd|am_kill|am_proc_died|webview.*(update|chang)|DEBUG  " | tail -60')); L(sh('dumpsys activity exit-info hu.lanna.muse | head -40')); L(sh('head -5 /proc/meminfo')); run(); time.sleep(6); return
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
J=png(sc);T=png(Image.open(R+'ik_alma.webp').convert('RGBA').resize((1024,1024)))
IM={'regi':('Regi.png',J,1000,'anna'),'jelenet':('Partika.png',J,2000,'anna'),'targy':('Alma.png',T,3000,'sarkany'),'kep2':('Kep2.png',J,4000,'sarkany'),'t2':('Alma2.png',T,5000,'anna')}
IM['d1']=('Dal1.mp3',base64.b64encode(open('teszt/a.mp3','rb').read()).decode(),6000,'zene');IM['d2']=('Dal2.mp3',base64.b64encode(open('teszt/b.mp3','rb').read()).decode(),5000,'zene')
U1='07aaaaaa-1111-4111-8111-000000000001';U2='07aaaaaa-1111-4111-8111-000000000002';LN=lambda u:base64.b64encode(('Dal: https://suno.com/song/'+u+'\n').encode()).decode()
IM['l1']=('Link1.txt',LN(U1),8000,'zene');IM['l2']=('Link2.txt',LN(U2),9000,'zene');IM['rossz']=('Rossz.txt',base64.b64encode(b'semmi').decode(),9500,'zene')
JEL=[];JPG=[False]
ON=['regi']
class Kisz(http.server.BaseHTTPRequestHandler):
    def do_GET(s):
        f=None
        if s.path.startswith('/embed/'): f=('text/html; charset=utf-8',open('teszt/embed.html','rb').read()) if U2 not in s.path or JPG[0] else 404
        elif s.path=='/hang.mp3': f=('audio/mpeg',open('teszt/a.mp3','rb').read())
        elif s.path.startswith('/jel'): JEL.append(s.path[5:]); f=('text/plain',b'ok')
        elif s.path.startswith('/image_'): f=('image/jpeg',open('/tmp/c.jpg','rb').read()) if U1 in s.path or JPG[0] else 404
        if f:
            if f==404: s.send_response(404); s.send_header('Content-Length','0'); s.end_headers(); return
            s.send_response(200); s.send_header('Content-Type',f[0]); s.send_header('Content-Length',str(len(f[1]))); s.end_headers(); s.wfile.write(f[1]); return
        if 'lista' in s.path: r=(lambda q:{'verzio':4,'kepek':[x for x in q if x['lada']!='zene'],'zenek':[x for x in q if x['lada']=='zene']})([{'id':k,'nev':IM[k][0],'ido':IM[k][2],'lada':IM[k][3]} for k in reversed(ON)])
        else: r={'adat':IM[s.path.split('kep=')[1]][1]}
        b=json.dumps(r).encode(); s.send_response(200); s.send_header('Content-Length',str(len(b))); s.end_headers(); s.wfile.write(b)
    def log_message(s,*a): pass
threading.Thread(target=http.server.ThreadingHTTPServer(('0.0.0.0',8000),Kisz).serve_forever,daemon=True).start()
def put(name,body):
    open('/tmp/r.xml','w').write('<map>'+body+'</map>'); a('push','/tmp/r.xml','/data/local/tmp/r.xml'); sh('chmod 644 /data/local/tmp/r.xml; run-as hu.lanna.muse mkdir -p shared_prefs; run-as hu.lanna.muse cp /data/local/tmp/r.xml shared_prefs/%s.xml'%name)

SDK=int(sh('getprop ro.build.version.sdk')); nav=48 if SDK<30 else 24
Q=min(72,(W/D-48)//5); K=min(16,(W/D-5*Q)//6); B0=(W/D-5*Q-4*K)//2
by=H-d(nav+34+Q/2); bx=[d(B0+i*(Q+K)+Q/2) for i in range(5)]
def run(*x): sh('am start -n hu.lanna.muse/.MainActivity '+' '.join(x))
HOLD,ZENE,ANNA,SARK,DOB=range(5)
def g(i,w=1.2): tap(bx[i],by,w)
def szol(t): L(t,'| szol:', 'state:started' in ' '.join(l for l in sh('dumpsys audio').splitlines() if 'AudioPlaybackConfiguration' in l and 'state:started' in l))
MID=(W/2,(H-d(nav))*.47); X=(W-d(44),d(80)); K1=(W*.27,d(220)); K2=(W*.75,d(220))
Image.composite(mu.resize((640,640)),Image.new('RGBA',(640,640),(120,200,255,255)),mu.resize((640,640))).convert('RGB').save('/tmp/c.jpg')
def jel(t): halal(t); L(t,JEL[:]); JEL.clear()
put('sarkany','<string name="cim">http://10.0.2.2:8000/exec</string><boolean name="volt" value="true"/>')
sh('settings put global hidden_api_policy 1')
run(); time.sleep(16); tap(*MID,2.5); tap(*MID,2)
ON.append('l1'); time.sleep(20); tap(*MID,1)
import threading
t0=time.time()
def lep(t): L('%5.1f'%(time.time()-t0),t,JEL[:]); JEL.clear()
time.sleep(9); lep('szol'); run('--ei fok 1'); time.sleep(1); lep('vegleg elvettek a hangot'); time.sleep(5); lep('+5mp'); shot('elvetel_utan')
run('--ei fok 2'); time.sleep(4); lep('atmenetileg elvettek'); run('--ei fok 0'); time.sleep(4); lep('visszaadtak'); shot('visszaadas_utan')
for k in range(7): time.sleep(4); lep('var'); shot('var%d'%k)
alive('vege'); L(sh('logcat -d | grep FOKUSZ'))
