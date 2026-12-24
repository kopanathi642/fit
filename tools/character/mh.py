"""Helpers to read the CC0 MakeHuman base mesh, targets, rig and weights."""
import json, os, re
import numpy as np
MH = '/home/claude/makehumancommunity/makehuman/makehuman/data'

def load_obj():
    v, vt, faces, group = [], [], [], None
    for line in open(f'{MH}/3dobjs/base.obj'):
        p = line.split()
        if not p: continue
        if p[0] == 'v': v.append([float(x) for x in p[1:4]])
        elif p[0] == 'vt': vt.append([float(x) for x in p[1:3]])
        elif p[0] == 'g': group = p[1]
        elif p[0] == 'f':
            c = [q.split('/') for q in p[1:]]
            faces.append((group, [int(a[0]) - 1 for a in c], [int(a[1]) - 1 for a in c]))
    return np.array(v), np.array(vt), faces

def load_target(path):
    idx, d = [], []
    for line in open(f'{MH}/targets/{path}.target'):
        if line.startswith('#') or not line.strip(): continue
        p = line.split(); idx.append(int(p[0])); d.append([float(x) for x in p[1:4]])
    return np.array(idx, dtype=int), np.array(d, dtype=float).reshape(-1, 3)

def load_rig():
    r = json.load(open(f'{MH}/rigs/default.mhskel'))
    w = json.load(open(f'{MH}/rigs/default_weights.mhw'))['weights']
    return r, w
