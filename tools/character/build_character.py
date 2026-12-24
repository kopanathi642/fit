"""Builds the FitX 3D human from the CC0 MakeHuman base mesh.

Output: human.json (header) + human.bin (little-endian arrays).
The app morphs, dresses and animates this data at run time (see trainer/human.js).
"""
import json, struct, sys, os
from collections import defaultdict
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mh import load_obj, load_target, load_rig

OUT = sys.argv[1] if len(sys.argv) > 1 else 'web'
v, vt, faces = load_obj()
rig, weights = load_rig()

# ------------------------------------------------------------------ skeleton
SIDES = ('L', 'R')
BONES = [('hips', None, 'pelvis.L', ['root', 'pelvis.L', 'pelvis.R']),
         ('spine1', 'hips', 'spine04.L', ['spine04', 'spine03']),
         ('spine2', 'spine1', None, ['spine02']),
         ('chest', 'spine2', None, ['spine01', 'breast.L', 'breast.R']),
         ('neck', 'chest', None, ['neck01', 'neck02']),
         ('head', 'neck', None, ['head']),
         ('jaw', 'head', None, ['jaw', 'special04', 'oris01', 'oris02', 'oris06.L', 'oris06.R', 'oris07.L', 'oris07.R', 'tongue00', 'tongue01', 'tongue02']),
         ('lid.L', 'head', None, ['orbicularis03.L']), ('lid.R', 'head', None, ['orbicularis03.R'])]
HEAD_OF = {'hips': 'pelvis.L', 'spine1': 'spine04', 'spine2': 'spine02', 'chest': 'spine01', 'neck': 'neck01', 'head': 'head', 'jaw': 'jaw', 'lid.L': 'orbicularis03.L', 'lid.R': 'orbicularis03.R'}
for s in SIDES:
    BONES += [(f'clavicle.{s}', 'chest', None, [f'clavicle.{s}', f'shoulder01.{s}']),
              (f'upperarm.{s}', f'clavicle.{s}', None, [f'upperarm01.{s}']),
              (f'upperarmTwist.{s}', f'upperarm.{s}', None, [f'upperarm02.{s}']),
              (f'lowerarm.{s}', f'upperarmTwist.{s}', None, [f'lowerarm01.{s}']),
              (f'lowerarmTwist.{s}', f'lowerarm.{s}', None, [f'lowerarm02.{s}']),
              (f'hand.{s}', f'lowerarmTwist.{s}', None, [f'wrist.{s}'] + [f'metacarpal{k}.{s}' for k in range(1, 5)])]
    HEAD_OF.update({f'clavicle.{s}': f'clavicle.{s}', f'upperarm.{s}': f'upperarm01.{s}', f'upperarmTwist.{s}': f'upperarm02.{s}',
                    f'lowerarm.{s}': f'lowerarm01.{s}', f'lowerarmTwist.{s}': f'lowerarm02.{s}', f'hand.{s}': f'wrist.{s}'})
    for f in range(1, 6):
        for k in range(1, 4):
            n = f'finger{f}-{k}.{s}'
            BONES.append((n, f'hand.{s}' if k == 1 else f'finger{f}-{k-1}.{s}', None, [n]))
            HEAD_OF[n] = n
    BONES += [(f'upperleg.{s}', 'hips', None, [f'upperleg01.{s}', f'upperleg02.{s}']),
              (f'lowerleg.{s}', f'upperleg.{s}', None, [f'lowerleg01.{s}', f'lowerleg02.{s}']),
              (f'foot.{s}', f'lowerleg.{s}', None, [f'foot.{s}']),
              (f'toes.{s}', f'foot.{s}', None, [f'toe{a}-{b}.{s}' for a in range(1, 6) for b in range(1, 4)])]
    HEAD_OF.update({f'upperleg.{s}': f'upperleg01.{s}', f'lowerleg.{s}': f'lowerleg01.{s}', f'foot.{s}': f'foot.{s}', f'toes.{s}': f'toe3-1.{s}'})
names = [b[0] for b in BONES]
bidx = {n: i for i, n in enumerate(names)}
W = np.zeros((len(v), len(names)))
claimed = {}
for n, _, _, src in BONES:
    for s in src: claimed[s] = {n: 1.0}
claimed['spine05'] = {'hips': .5, 'spine1': .5}
claimed['neck03'] = {'neck': .5, 'head': .5}
for bn, lst in weights.items():
    tgt = claimed.get(bn, {'head': 1.0})        # every remaining bone is part of the face
    for i, w in lst:
        for t, k in tgt.items(): W[i, bidx[t]] += w * k
W /= W.sum(1, keepdims=True)

def joint_vertices(n):
    return rig['joints'][rig['bones'][HEAD_OF[n]]['head']]
Jv = [joint_vertices(n) for n in names]
extra = {'eye.L': rig['joints'][rig['bones']['eye.L']['head']], 'eye.R': rig['joints'][rig['bones']['eye.R']['head']],
         'fingerTip.L': rig['joints'][rig['bones']['finger3-3.L']['tail']], 'fingerTip.R': rig['joints'][rig['bones']['finger3-3.R']['tail']],
         'thumbTip.L': rig['joints'][rig['bones']['finger1-3.L']['tail']], 'thumbTip.R': rig['joints'][rig['bones']['finger1-3.R']['tail']]}
Jall = Jv + list(extra.values())
jnames = names + list(extra)

# ------------------------------------------------------------------ parts
grp = defaultdict(list)
for n, f, t in faces: grp[n].append((f, t))
body = grp['body']; tights = grp['helper-tights']
eyes = grp['helper-l-eye'] + grp['helper-r-eye']
lashes = [x for n in grp if 'eyelashes' in n for x in grp[n]]

def tris(fs):
    out = []
    for f, t in fs:
        out.append([(f[0], t[0]), (f[1], t[1]), (f[2], t[2])])
        if len(f) == 4: out.append([(f[0], t[0]), (f[2], t[2]), (f[3], t[3])])
    return out

# base vertices kept, renumbered
used = sorted({i for part in (body, tights, eyes, lashes) for f, _ in part for i in f})
new = {o: i for i, o in enumerate(used)}
base = v[used]
WW = W[used]
order = np.argsort(-WW, axis=1)[:, :4]
ww = np.take_along_axis(WW, order, 1); ww /= ww.sum(1, keepdims=True)
wq = np.round(ww * 255).astype(int); wq[:, 0] += 255 - wq.sum(1)

parts = {}
for name, part, with_uv in (('body', body, True), ('tights', tights, False), ('eyes', eyes, True), ('lashes', lashes, True)):
    key, vmap, uv, index = {}, [], [], []
    for tri in tris(part):
        for a, b in tri:
            k = (a, b if with_uv else 0)
            if k not in key:
                key[k] = len(vmap); vmap.append(new[a]); uv.append(vt[b] if with_uv else (0, 0))
            index.append(key[k])
    parts[name] = (np.array(vmap), np.array(uv), np.array(index))
    print(name, 'render verts', len(vmap), 'tris', len(index) // 3)

# ------------------------------------------------------------------ targets
T = []
def add(name, path_list):
    d = np.zeros_like(v)
    for path, k in path_list:
        i, x = load_target(path); d[i] += x * k
    T.append((name, d))
for g in ('male', 'female'):
    for m in ('min', 'average', 'max'):
        for w in ('min', 'average', 'max'):
            add(f'{g}-{m}muscle-{w}weight', [(f'macrodetails/universal-{g}-young-{m}muscle-{w}weight', 1)])
    add(f'{g}-old', [(f'macrodetails/universal-{g}-old-averagemuscle-averageweight', 1), (f'macrodetails/universal-{g}-young-averagemuscle-averageweight', -1)])
    for r in ('african', 'asian', 'caucasian'):
        add(f'{g}-face-{r}', [(f'macrodetails/{r}-{g}-young', 1)])
def both(p): return [(p.format('l'), 1), (p.format('r'), 1)]
M = 'measure/measure-'
for n, p in {'shoulders': M + 'shoulder-dist', 'arms': M + 'upperarm-circ', 'chest': M + 'bust-circ', 'waist': M + 'waist-circ', 'hips': M + 'hips-circ',
             'thighs': M + 'thigh-circ', 'calves': M + 'calf-circ', 'neck': M + 'neck-circ', 'upperleg': M + 'upperleg-height', 'lowerleg': M + 'lowerleg-height',
             'torso': M + 'napetowaist-dist'}.items():
    add(n + '+', [(p + '-incr', 1)]); add(n + '-', [(p + '-decr', 1)])
for n in ('oval', 'round', 'rectangular', 'square', 'triangular', 'diamond', 'invertedtriangular'):
    add('head-' + n, [('head/head-' + n, 1)])
import glob
from mh import MH
have = {os.path.relpath(p, MH + '/targets')[:-7] for p in glob.glob(MH + '/targets/**/*.target', recursive=True)}
for n, p in {'nose-width': 'nose/nose-scale-horiz', 'nose-length': 'nose/nose-scale-vert', 'lips-size': 'mouth/mouth-scale-vert', 'mouth-width': 'mouth/mouth-scale-horiz',
             'chin-height': 'chin/chin-height', 'chin-width': 'chin/chin-width', 'jaw-drop': 'chin/chin-jaw-drop', 'headfat': 'head/head-fat'}.items():
    if p + '-incr' in have:
        add(n + '+', [(p + '-incr', 1)]); add(n + '-', [(p + '-decr', 1)])
    else: print('no target', p)

# ------------------------------------------------------------------ write
blob = bytearray(); head = {'unit': 'decimetre', 'source': 'MakeHuman base mesh hm08, targets and rig (CC0 1.0)'}
def put(a, dt):
    a = np.ascontiguousarray(a, dtype=dt)
    while len(blob) % 4: blob.append(0)
    o = len(blob); blob.extend(a.tobytes()); return {'o': o, 'n': int(a.size), 't': np.dtype(dt).name}
head['vertices'] = len(used)
head['base'] = put(base, '<f4'); head['skinIndex'] = put(order, 'u1'); head['skinWeight'] = put(wq, 'u1')
head['bones'] = [{'name': n, 'parent': bidx[p] if p else -1} for n, p, _, _ in BONES]
head['joints'] = {'names': jnames, 'pos': put(np.array([v[j].mean(0) for j in Jall]), '<f4')}
head['parts'] = {n: {'map': put(m, '<u2'), 'uv': put(u, '<f4'), 'index': put(i, '<u2')} for n, (m, u, i) in parts.items()}
head['targets'] = []
usedA = np.array(used)
for n, d in T:
    du = d[usedA]; nz = np.where(np.abs(du).max(1) > 1e-4)[0]
    s = max(np.abs(du).max(), 1e-6) / 32767
    head['targets'].append({'name': n, 'scale': float(s), 'idx': put(nz, '<u2'), 'd': put(np.round(du[nz] / s), '<i2'),
                            'j': put(np.array([d[j].mean(0) for j in Jall]), '<f4')})
os.makedirs(OUT, exist_ok=True)
open(f'{OUT}/human.bin', 'wb').write(blob)
json.dump(head, open(f'{OUT}/human.json', 'w'), separators=(',', ':'))
import gzip
print('bones', len(names), 'targets', len(T), 'bin', len(blob) // 1024, 'KB, gz', len(gzip.compress(bytes(blob), 6)) // 1024, 'KB')
np.savez('/tmp/char_debug.npz', base=base, vmap=parts['body'][0], uv=parts['body'][1], index=parts['body'][2])
