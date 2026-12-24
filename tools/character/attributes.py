"""Adds ambient occlusion and muscle regions to human.json/human.bin."""
import json, sys, os
import numpy as np, trimesh
OUT = sys.argv[1] if len(sys.argv) > 1 else 'web'
H = json.load(open(f'{OUT}/human.json')); blob = bytearray(open(f'{OUT}/human.bin', 'rb').read())
def arr(d): return np.frombuffer(bytes(blob), dtype=d['t'], count=d['n'], offset=d['o'])
base = arr(H['base']).reshape(-1, 3).astype(float); N = len(base)
SI = arr(H['skinIndex']).reshape(-1, 4).astype(int); SW = arr(H['skinWeight']).reshape(-1, 4) / 255.
names = [b['name'] for b in H['bones']]; J = arr(H['joints']['pos']).reshape(-1, 3); jn = H['joints']['names']
P = {n: J[i].astype(float) for i, n in enumerate(jn)}
W = np.zeros((N, len(names))); np.add.at(W, (np.arange(N)[:, None], SI), SW)
def bw(*n): return sum(W[:, names.index(x)] for x in n)
tri = {}
for part in ('body', 'tights'):
    d = H['parts'][part]; tri[part] = arr(d['map']).astype(int)[arr(d['index']).astype(int)].reshape(-1, 3)
nrm = np.zeros_like(base)
for t in tri.values():
    fn = np.cross(base[t[:, 1]] - base[t[:, 0]], base[t[:, 2]] - base[t[:, 0]])
    for k in range(3): np.add.at(nrm, t[:, k], fn)
nrm /= np.maximum(np.linalg.norm(nrm, axis=1, keepdims=True), 1e-9)

# ---------------------------------------------------------------- ambient occlusion
rng = np.random.default_rng(4); K = 96
i = np.arange(K) + .5; ph = np.arccos(1 - 2 * i / K); th = np.pi * (1 + 5 ** .5) * i
dirs = np.c_[np.cos(th) * np.sin(ph), np.sin(th) * np.sin(ph), np.cos(ph)]
mesh = trimesh.Trimesh(base, tri['body'], process=False)
used = np.unique(np.r_[tri['body'].ravel(), tri['tights'].ravel()])
ao = np.ones(N)
acc = np.zeros(N); wsum = np.zeros(N)
for d in dirs:
    c = nrm[used] @ d; ok = c > .08; ids = used[ok]
    o = base[ids] + nrm[ids] * .03
    loc, ray, _ = mesh.ray.intersects_location(o, np.tile(d, (len(ids), 1)), multiple_hits=False)
    occ = np.zeros(len(ids)); occ[ray] = np.exp(-np.linalg.norm(loc - o[ray], axis=1) / 1.6)
    np.add.at(acc, ids, occ * c[ok]); np.add.at(wsum, ids, c[ok])
ao = 1 - acc / np.maximum(wsum, 1e-6)

# ---------------------------------------------------------------- muscle regions
M = ['none', 'chest_upper', 'chest_lower', 'shoulders', 'biceps', 'triceps', 'forearms', 'traps', 'lats', 'lower_back', 'abs_upper', 'abs_lower',
     'obliques', 'glutes', 'hips', 'quads', 'hamstrings', 'adductors', 'abductors', 'calves']
mid = np.zeros(N, int); x, y, z = base.T; ax = np.abs(x); nx, ny, nz = nrm.T
S = np.sign(x)
def setm(cond, name): mid[(mid == 0) & cond] = M.index(name)
head = bw('head', 'neck', 'jaw', 'lid.L', 'lid.R') > .55
hand = sum(bw(n) for n in names if n.startswith(('hand', 'finger'))) > .5
foot = sum(bw(n) for n in names if n.startswith(('foot', 'toes'))) > .5
arm = np.zeros(N); fore = np.zeros(N); t = np.zeros(N); ant = np.zeros(N)
for s in 'LR':
    a = bw(f'upperarm.{s}', f'upperarmTwist.{s}'); f = bw(f'lowerarm.{s}', f'lowerarmTwist.{s}')
    A, B, C = P[f'upperarm.{s}'], P[f'lowerarm.{s}'], P[f'hand.{s}']
    u = B - A; L = np.linalg.norm(u); u /= L; g = C - B; g = g - (g @ u) * u; g /= np.linalg.norm(g)
    sel = (a + f) > .3; t[sel] = ((base[sel] - A) @ u) / L; ant[sel] = nrm[sel] @ g; arm += a; fore += f
leg = bw('upperleg.L', 'upperleg.R'); shin = bw('lowerleg.L', 'lowerleg.R'); clav = bw('clavicle.L', 'clavicle.R')
free = ~(head | hand | foot)
setm(free & (fore > .5), 'forearms')
setm(free & (arm + .6 * clav > .5) & (arm > .15) & (t < .42) & (ax > 1.55), 'shoulders')
setm(free & (arm > .5) & (ant >= 0), 'biceps'); setm(free & (arm > .5), 'triceps')
setm(free & (shin > .5) & (nz < .1) & (y > -6.2), 'calves'); setm(free & (shin > .5), 'none')
low = free & (shin <= .5) & (arm <= .5) & (fore <= .5)
out = nx * S
setm(low & (nz < -.05) & (y > -.95) & (y < 1.25) & (ax < 1.75), 'glutes')
setm(low & (y > -.6) & (y < 1.5) & (out > .55), 'hips')
setm(low & (y < .45) & (out < -.45) & (y > -2.6), 'adductors')
setm(low & (y < .45) & (out > .8) & (np.abs(nz) < .5), 'abductors')
setm(low & (y < .55) & (nz > 0), 'quads'); setm(low & (y < .0), 'hamstrings')
setm(low & (y > 4.95) & (ny > .35) & (z < .75) & (ax < 1.8), 'traps')
setm(low & (nz > .0) & (y >= 4.95) & (y < 5.95), 'chest_upper'); setm(low & (nz > .0) & (y >= 4.05) & (y < 4.95) & (ax < 1.75), 'chest_lower')
setm(low & (nz > .25) & (y >= 2.55) & (y < 4.05) & (ax < .82), 'abs_upper'); setm(low & (nz > .25) & (y >= .45) & (y < 2.55) & (ax < .82), 'abs_lower')
setm(low & (y >= .8) & (y < 4.0) & (nz > -.45), 'obliques')
setm(low & (nz < 0) & (y > 4.75) & (ax < 1.0), 'traps'); setm(low & (nz < 0) & (y > 5.35), 'traps')
setm(low & (y >= 2.75) & (y < 5.4), 'lats'); setm(low & (y >= 1.0) & (y < 2.9), 'lower_back')
print({M[k]: int((mid == k).sum()) for k in range(len(M))})
def put(a, dt):
    a = np.ascontiguousarray(a, dtype=dt)
    while len(blob) % 4: blob.append(0)
    o = len(blob); blob.extend(a.tobytes()); return {'o': o, 'n': int(a.size), 't': np.dtype(dt).name}
H['ao'] = put(np.round(ao * 255), 'u1'); H['muscle'] = put(mid, 'u1'); H['muscles'] = M
open(f'{OUT}/human.bin', 'wb').write(blob); json.dump(H, open(f'{OUT}/human.json', 'w'), separators=(',', ':'))
print('ao', np.percentile(ao[used], [1, 10, 50, 90]).round(2), 'size', len(blob) // 1024, 'KB')
