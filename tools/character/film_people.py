"""Films the 3D person like a phone on the floor or a chair would: portrait 480x640, wide lens, slightly tilted. Writes JPEG frames."""
import sys, json, base64, os, time
from playwright.sync_api import sync_playwright
from shot import serve
ARGS = ['--no-sandbox', '--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--no-proxy-server']
SETUP = """async ([c])=>{ const {MOVES,phaseAt}=await import('./moves.js'); window.ORIG=window.ORIG||{}; const id=c.move; ORIG[id]=ORIG[id]||MOVES[id].pose; const m=MOVES[id]; m.pose=(p,B,s)=>ORIG[id](m.kind==='rep'?p*(c.limit||1):p,B,s);
 const R=S.r.render.bind(S.r); window.RENDER=window.RENDER||R; S.r.render=()=>{}; S.r.shadowMap.enabled=false; S.ratio=1; S.r.setPixelRatio(1);
 FitX.run([['gym',c.gym||'home',{}],['mode','coach'],['look',c.who],['progress',0],['highlight',[]],['play',id,{cut:true}],['view','front']]); S.playing=false; for(let i=0;i<3;i++)S.step(1.2);
 const len=m.kind==='cycle'?m.period:m.kind==='hold'?1:phaseAt(m,0).len; const total=m.kind==='hold'?c.reps:len*c.reps; let lo=[9,9],hi=[-9,-9];
 for(let i=0;i<14;i++){ S.t=len*(m.alternate?2:1)*i/14; S.step(0); const P=S.main.rig.P, g=S.main.group.position; for(const k in P){ const v=P[k]; const x=(v.x+g.x)*Math.cos(-c.az)+(v.z+g.z)*Math.sin(-c.az), y=v.y+g.y; lo[0]=Math.min(lo[0],x);hi[0]=Math.max(hi[0],x);lo[1]=Math.min(lo[1],y);hi[1]=Math.max(hi[1],y);} }
 hi[1]+=.16; const f=c.fov*Math.PI/360, d=Math.max((hi[1]-lo[1])/2/Math.tan(f)*1.18, (hi[0]-lo[0]+.3)/2/Math.tan(f)/.75*1.12, 2.0)+.35; window.CAM=S.cam.clone(); CAM.fov=c.fov; CAM.aspect=.75; CAM.near=.05; CAM.updateProjectionMatrix(); window.CFG={az:c.az,x:(lo[0]+hi[0])/2,y:(lo[1]+hi[1])/2,h:c.h,d}; return [total,d,m.kind]; }"""
FR = """([t])=>{ const c=CFG; S.t=t; S.step(0); S.turn.rotation.y=-c.az; S.turn.updateMatrixWorld(true); CAM.position.set(c.x,c.h,c.d); CAM.lookAt(c.x,c.y,0); CAM.updateMatrixWorld(true); RENDER(S.scene,CAM); return S.canvas.toDataURL('image/jpeg',.86).split(',')[1]; }"""
def film(jobs, out):
    port = serve()
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path='/usr/bin/google-chrome', args=ARGS); pg = b.new_page(viewport={'width': 480, 'height': 640}); pg.on('pageerror', lambda e: print('ERR', e))
        pg.add_init_script("window.FITX_TEST=true;window.FitXHost={onEvent:s=>{}};"); pg.goto(f'http://127.0.0.1:{port}/index.html'); pg.wait_for_function('window.READY', timeout=90000)
        for j in jobs:
            d = os.path.join(out, j['name']); os.makedirs(d, exist_ok=True)
            if os.path.exists(d + '/done'): continue
            t0 = time.time(); total, dist, kind = pg.evaluate(SETUP, [j]); fps = j['fps']; n = int((total + 1.4) * fps)
            for i in range(n):
                t = max(0, i / fps - .8); t = min(t, total - .001) if kind != 'hold' else t
                open(f"{d}/{i:04d}.jpg", 'wb').write(base64.b64decode(pg.evaluate(FR, [t])))
            open(d + '/done', 'w').write(json.dumps(j)); print(j['name'], n, 'frames', round(dist, 2), 'm', round(time.time() - t0, 1), 's', flush=True)
        b.close()
if __name__ == '__main__': film(json.load(open(sys.argv[1])), sys.argv[2])
