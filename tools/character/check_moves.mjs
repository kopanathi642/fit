// Checks every movement on eight different bodies: nothing goes through the floor, planted feet stay planted,
// hands and feet reach their targets, and no elbow or knee bends further than a real one can.
import fs from 'node:fs'; import path from 'node:path'; import { pathToFileURL } from 'node:url';
const dir = path.resolve(process.argv[2] || 'web'); const at = f => pathToFileURL(path.join(dir, f)).href;
globalThis.fetch = async u => { const b = fs.readFileSync(path.join(dir, u)); return { json: async () => JSON.parse(b), arrayBuffer: async () => b.buffer.slice(b.byteOffset, b.byteOffset + b.byteLength) }; };
const THREE = await import(at('three.module.min.js')); const { loadHumanData, Human, DEFAULT_LOOK } = await import(at('human.js')); const { MOVES } = await import(at('moves.js'));
const h = new Human(await loadHumanData('')); let bad = 0, n = 0; const worst = {};
const bodies = [['male', 160, 55, .3], ['male', 175, 72, .5], ['male', 192, 98, .8], ['male', 170, 105, .2], ['female', 150, 45, .3], ['female', 163, 57, .5], ['female', 178, 70, .8], ['female', 160, 92, .2]];
const ang = (a, b, c) => 180 - a.clone().sub(b).angleTo(c.clone().sub(b)) * 57.2958;
for (const [sex, heightCm, weightKg, muscle] of bodies) {
  h.setLook({ ...DEFAULT_LOOK, sex, heightCm, weightKg, muscle, hair: 'bald' }); const R = h.rig;
  for (const [id, m] of Object.entries(MOVES)) for (const side of m.alternate ? ['L', 'R'] : ['L']) for (let i = 0; i <= 20; i++) {
    const p = m.kind === 'cycle' ? i / 21 : i / 20, pose = m.pose(p, R.B, side), miss = h.apply(pose), P = R.P, issues = []; n++;
    if (miss > .02) issues.push(['reach', miss]);
    for (const s of 'LR') {
      const l = pose.leg[s]; if (l.ball) { const e = P[`toes.${s}`].distanceTo(l.ball); if (e > .012) issues.push(['foot slides', e]); if (P[`toes.${s}`].y < R.B.ballH - .006) issues.push(['foot under floor', P[`toes.${s}`].y]); }
      for (const [j, min] of [['hand', .024], ['lowerarm', .032], ['lowerleg', .045], ['foot', .045]]) if (P[`${j}.${s}`].y < min) issues.push([`${j} under floor`, P[`${j}.${s}`].y]);
      const k = ang(P[`upperleg.${s}`], P[`lowerleg.${s}`], P[`foot.${s}`]), e = ang(P[`upperarm.${s}`], P[`lowerarm.${s}`], P[`hand.${s}`]); if (k > 158) issues.push(['knee bend', k]); if (e > 152) issues.push(['elbow bend', e]);
    }
    if (P.head.y < .07) issues.push(['head under floor', P.head.y]); if (Object.values(P).some(v => Number.isNaN(v.x + v.y + v.z))) issues.push(['NaN', 0]);
    for (const [w, x] of issues) { bad++; const key = id + ' | ' + w; if (!worst[key] || Math.abs(x) > Math.abs(worst[key][0])) worst[key] = [+x.toFixed(3), sex, heightCm, weightKg, 'p=' + p.toFixed(2), side]; }
  }
}
console.log(`${n} poses checked on ${bodies.length} bodies, ${bad} problems`); for (const k in worst) console.log('  ', k, ...worst[k]); process.exit(bad ? 1 : 0);
