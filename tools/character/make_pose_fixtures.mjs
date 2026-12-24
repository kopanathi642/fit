// Films the 3D trainer with a virtual phone camera and saves the body points the app would see.
// The unit tests use these to prove that the rep counter counts real movement and ignores half reps.
// usage: node make_pose_fixtures.mjs <trainer folder> <out.json.gz>
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path'; import { pathToFileURL } from 'node:url';
const dir = path.resolve(process.argv[2]), at = f => pathToFileURL(path.join(dir, f)).href;
globalThis.fetch = async u => { const b = fs.readFileSync(path.join(dir, u)); return { json: async () => JSON.parse(b), arrayBuffer: async () => b.buffer.slice(b.byteOffset, b.byteOffset + b.byteLength) }; };
const { loadHumanData, Human, DEFAULT_LOOK } = await import(at('human.js')); const { MOVES, phaseAt } = await import(at('moves.js')); const h = new Human(await loadHumanData(''));
const IDX = { 0: 'nose', 7: 'earL', 8: 'earR', 11: 'upperarm.L', 12: 'upperarm.R', 13: 'lowerarm.L', 14: 'lowerarm.R', 15: 'hand.L', 16: 'hand.R', 23: 'upperleg.L', 24: 'upperleg.R', 25: 'lowerleg.L', 26: 'lowerleg.R', 27: 'foot.L', 28: 'foot.R', 31: 'toes.L', 32: 'toes.R' };
let seed = 5; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647, gauss = () => Math.sqrt(-2 * Math.log(rnd() + 1e-9)) * Math.cos(6.283 * rnd());
function film(id, view, body, reps, limit, fps = 12) {
  h.setLook({ ...DEFAULT_LOOK, hair: 'bald', ...body }); const m = MOVES[id], az = view === 'front' ? .12 : view === 'side' ? 1.45 : view, frames = []; const len = m.kind === 'cycle' ? m.period : m.kind === 'hold' ? 1 : phaseAt(m, 0).len, total = len * reps + 1.2; let bb = null; const all = [];
  for (let i = 0; i <= total * fps; i++) { const t = Math.max(0, i / fps - .8), f = phaseAt(m, Math.min(t, len * reps - .001)), p = m.kind === 'hold' ? 1 : f.p * limit; h.apply(m.pose(m.kind === 'cycle' ? f.p : p, h.rig.B, f.side)); const P = h.rig.P, R = h.rig.R, o = {};
    for (const k in IDX) { const n = IDX[k]; let v; if (P[n]) v = P[n].clone(); else { v = P.head.clone().add(new P.head.constructor(n === 'earL' ? .07 : n === 'earR' ? -.07 : 0, .06, n === 'nose' ? .11 : .0).applyQuaternion(R.head)); } const c = Math.cos(az), s = Math.sin(az); o[k] = [v.x * c - v.z * s, v.y, v.x * s + v.z * c]; } all.push([i / fps, o]); }
  let lo = [9, 9], hi = [-9, -9]; for (const [, o] of all) for (const k in o) for (const j of [0, 1]) { lo[j] = Math.min(lo[j], o[k][j]); hi[j] = Math.max(hi[j], o[k][j]); }
  const cx = (lo[0] + hi[0]) / 2, cy = (lo[1] + hi[1]) / 2, aspect = .75, need = Math.max((hi[1] - lo[1]) / .74, (hi[0] - lo[0]) / (.80 * aspect)), dist = 3.0, scale = 1 / need;
  for (const [t, o] of all) { const hx = (o[23][0] + o[24][0]) / 2, hy = (o[23][1] + o[24][1]) / 2, hz = (o[23][2] + o[24][2]) / 2; frames.push([Math.round(t * 1000), Object.keys(IDX).map(k => { const q = o[k], w = dist / (dist - q[2]), far = q[2] < hz - .10 && view !== 'front'; return [+(((q[0] - cx) * w * scale) / aspect + .5 + gauss() * .0022).toFixed(4), +(.5 - (q[1] - cy) * w * scale + gauss() * .0022).toFixed(4), far ? .62 : .96, +(q[0] - hx + gauss() * .006).toFixed(3), +(hy - q[1] + gauss() * .006).toFixed(3), +(hz - q[2] + gauss() * .012).toFixed(3)]; })]); }
  return { id, view, reps, limit, aspect, frames };
}
const M = { sex: 'male', heightCm: 176, weightKg: 74, muscle: .5 }, F = { sex: 'female', heightCm: 160, weightKg: 62, muscle: .35 }, out = [];
const jobs = { squat: ['side', 'front', .7], goblet_squat: ['side', 'front'], sumo_squat: ['front'], reverse_lunge: ['side'], split_squat: ['side'], side_lunge: ['front'], hip_hinge: ['side'], romanian_deadlift: ['side'], glute_bridge: ['side'], pushup: ['side'], knee_pushup: ['side'], incline_pushup: ['side'], close_pushup: ['side'], pike_pushup: ['side'], shoulder_press: ['front'], lateral_raise: ['front'], curl: ['front', 'side'], hammer_curl: ['front', 'side'], row: ['side'], triceps_extension: ['side'], crunch: ['side'], jumping_jack: ['front'], high_knees: ['side'], mountain_climber: ['side'] };
for (const id in jobs) for (const v of jobs[id]) { out.push(film(id, v, v === 'front' ? F : M, 4, 1)); if (MOVES[id].kind === 'rep') out.push(film(id, v, M, 3, id.endsWith('pushup') ? .38 : .5)); }
out.push(film('plank', 'side', M, 6, 1), film('wall_sit', 'side', F, 6, 1), film('idle', 'front', M, 2, 1), film('idle', 'side', F, 2, 1));
fs.writeFileSync(process.argv[3], zlib.gzipSync(JSON.stringify({ points: Object.keys(IDX).map(Number), films: out }), { level: 9 })); console.log(out.length, 'films', fs.statSync(process.argv[3]).size >> 10, 'KB');
