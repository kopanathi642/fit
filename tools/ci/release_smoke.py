"""Uses the shrunk release app on the running emulator: first start, plan, video workout and camera workout. Fails on a crash.
usage: python3 release_smoke.py <release.apk> <picture folder>"""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET
apk, out = sys.argv[1:3]; os.makedirs(out, exist_ok=True); PKG = next(l.split('=')[1].strip() for l in open('gradle.properties') if l.startswith('fitx.applicationId=')); n = 0
def adb(*a, raw=False): r = subprocess.run(['adb', *a], capture_output=True, timeout=120); return r.stdout if raw else r.stdout.decode(errors='ignore')
def shot(name):
    global n; open(f'{out}/{n:02d}_{name}.png', 'wb').write(adb('exec-out', 'screencap', '-p', raw=True)); n += 1
def screen():
    for _ in range(6):
        t = adb('exec-out', 'uiautomator', 'dump', '/dev/tty'); i = t.find('<?xml'); j = t.rfind('</hierarchy>')
        if i >= 0 and j > i: return list(ET.fromstring(t[i:j + 12]).iter('node'))
        time.sleep(1)
    return []
def alive():
    if adb('shell', 'pidof', PKG).strip(): return
    signs = ('ANR in', 'Reason:', 'Killing', 'has died', 'lmkd', 'lowmemorykiller', 'Fatal signal', 'FATAL', 'backtrace', 'E AndroidRuntime', 'FitXCamera', 'E chromium', 'F DEBUG', 'aw_browser')
    shot('stopped'); raise SystemExit('The app has stopped.\n' + '\n'.join([l for l in adb('logcat', '-d').split('\n') if any(x in l for x in signs)][-70:]))
def find(tag=None, text=None, wait=40):
    end = time.time() + wait
    while time.time() < end:
        for x in screen():
            if (tag and x.get('resource-id') == tag) or (text and (text in (x.get('text') or '') or text in (x.get('content-desc') or ''))): return [int(v) for v in re.findall(r'\d+', x.get('bounds'))]
        alive(); time.sleep(1)
    shot('missing'); print('\n'.join([l for l in adb('logcat', '-d').split('\n') if 'FitX' in l or 'Caused by' in l][-40:])); raise SystemExit(f'Never saw {tag or text}. On screen: {[x.get("text") for x in screen() if x.get("text")][:40]}')
def tap(**k): b = find(**k); adb('shell', 'input', 'tap', str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2)); time.sleep(1.2)
adb('shell', 'settings', 'put', 'global', 'hide_error_dialogs', '1'); time.sleep(25); adb('uninstall', PKG); print(adb('install', '-r', apk)); adb('logcat', '-c'); adb('shell', 'monkey', '-p', PKG, '-c', 'android.intent.category.LAUNCHER', '1')
find(tag='start', wait=60); time.sleep(12); shot('release_welcome'); tap(tag='start'); tap(tag='name'); adb('shell', 'input', 'text', 'Kumar'); time.sleep(1)
for _ in range(8): tap(tag='next')
find(tag='startWorkout'); time.sleep(6); shot('release_home'); tap(tag='startWorkout'); tap(tag='noCamera'); time.sleep(6); shot('release_warmup'); alive()
for _ in range(3): tap(tag='skip')
find(text='set'); time.sleep(3); shot('release_demo'); find(tag='bigNumber'); alive()
adb('shell', 'pm', 'grant', PKG, 'android.permission.CAMERA'); tap(text='More options'); tap(text='Train with AI Coach'); tap(tag='allowCamera'); find(text='Looking for you', wait=60); time.sleep(10); shot('release_camera'); alive()
for k in range(5):
    adb('shell', 'am', 'force-stop', PKG); time.sleep(2); t = adb('shell', 'am', 'start', '-W', '-n', f'{PKG}/com.kopanathi.fitx.MainActivity'); print('cold start', k + 1, re.findall(r'TotalTime: (\d+)', t), 'ms'); find(tag='tab_HOME', wait=60); time.sleep(6); alive()
shot('release_restarted')
bad = [l for l in adb('logcat', '-d').split('\n') if 'FATAL EXCEPTION' in l or 'Fatal signal' in l]; assert not bad, bad[:5]; print('The release app works: start, plan, workout, camera and body tracker.')
