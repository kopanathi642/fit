// Every FitX movement, written as joint positions of a real body. p runs 0 (start) to 1 (end of the range).
// Lengths come from the user's own body (B), so the same movement fits every height and limb length.
import * as THREE from './three.module.min.js';
import { v, rx, ry, rz, mulq, D2R } from './rig.js';
const Q = THREE.Quaternion, lerp = THREE.MathUtils.lerp, clamp = THREE.MathUtils.clamp;
const ss = (a, b, x) => { const t = clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); };
const pair = f => ({ L: f(1, 'L'), R: f(-1, 'R') });
const legD = (B, k) => Math.sqrt(B.thigh ** 2 + B.shin ** 2 + 2 * B.thigh * B.shin * Math.cos(k * D2R));
const UP = v(0, 1, 0), FWD = v(0, 0, 1);
const armDown = (k, o = {}) => ({ dir: v(.16 * k, -1, .02), elbow: 16, pole: v(.35 * k, 0, -1), palm: v(-k, 0, .15), palmSpace: 'chest', grip: .22, ...o });
const mixArm = (a, b, t) => ({ ...a, ...b, dir: a.dir.clone().normalize().lerp(b.dir.clone().normalize(), t), pole: a.pole.clone().lerp(b.pole, t), elbow: lerp(a.elbow || 0, b.elbow || 0, t), grip: lerp(a.grip ?? .2, b.grip ?? .2, t), palm: a.palm && b.palm ? a.palm.clone().lerp(b.palm, t) : b.palm || a.palm });

/** Standing on both feet with a given knee bend; hips sit `back` metres behind the ankles. */
function stand(B, { width = B.hipW * 1.15, knee = 4, back = 0, lean = 0, out = 8, lift = 0, spine = {}, arm, head = {} } = {}) {
  const d = legD(B, Math.max(knee, 3)), ang = lift * D2R, ankleY = B.ballH + Math.sin(ang) * B.footL + Math.cos(ang) * (B.ankleH - B.ballH), ankleZ = B.footL - Math.cos(ang) * B.footL + Math.sin(ang) * (B.ankleH - B.ballH);
  const dx = width - B.hipW, y = ankleY + Math.sqrt(Math.max(d * d - dx * dx - back * back, .01)) + B.hipDrop;
  return { hips: { pos: v(0, y, ankleZ - back), rot: rx(lean) }, spine, head: { world: new Q(), ...head }, arm: arm || pair(k => armDown(k)), leg: pair(k => ({ ball: v(width * k + Math.sin(out * D2R) * B.footL * k, B.ballH, Math.cos(out * D2R) * B.footL), out, lift })) };
}
function balancedLean(B, knee, back, armsForward) {   // torso angle that keeps the weight over the middle of the foot
  const mid = B.footL * .42, need = (mid - (.12 * 0 + .2 * (-back * .5)) + .68 * back) / .68 - (armsForward ? .10 * B.arm : 0);
  return clamp(Math.asin(clamp((need) / (B.torso * .95), 0, .9)) / D2R, 2, 48);
}
function squat(p, B, { width = B.shoulderW * .98, out = 16, max = 112, arms = 'front' } = {}) {
  const knee = lerp(5, max, p), a = knee * .27 * D2R, t = knee * .73 * D2R, back = B.thigh * Math.sin(t) - B.shin * Math.sin(a), lean = balancedLean(B, knee, back, arms === 'front') * ss(0, .25, p);
  const arm = arms === 'front' ? pair(k => mixArm(armDown(k), { dir: v(.10 * k, .04, 1), elbow: 8, pole: v(.6 * k, -1, 0), palm: v(0, -1, 0), world: true, grip: .1 }, ss(0, .6, p)))
    : pair(k => ({ at: { bone: 'chest', off: v(.055 * k, B.J['upperarm.L'].y - B.J.chest.y - .10, B.J.chest.z * -1 + .27) }, pole: v(.75 * k, -1, .25), palm: v(-k, .1, -.2), palmSpace: 'chest', fingers: null, grip: .55 }));
  if (arms === 'front' && p < .001) arm.L.world = arm.R.world = true;
  return { ...stand(B, { width, knee, back, lean, out, arm, spine: { bend: -3 * p }, head: { pitch: 6 * p } }) };
}
/** Straight body line from the toes: push-ups, high planks, mountain climbers. */
function prone(B, shoulderY, { hands, elbowPole, foot = 76, sag = 0, pike = 0, headUp = 14, kneesDown = false, z0 = 0, handX = B.shoulderW * 1.25, palmY = .034, base = 0, arm } = {}) {
  const lx = B.hipW * .75, pose = { spine: { bend: sag }, head: { pitch: -headUp } }; let hip, beta;
  const legLen = kneesDown ? B.thigh : B.leg * .9985, L = legLen + B.torso;
  const f = foot * D2R, ballZ = z0, ank = v(0, B.ballH + Math.sin(f) * B.footL + Math.cos(f) * (B.ankleH - B.ballH), ballZ - Math.cos(f) * B.footL + Math.sin(f) * (B.ankleH - B.ballH));
  const piv = kneesDown ? v(0, .062, z0) : ank;
  beta = Math.asin(clamp((shoulderY - piv.y) / L, -.3, .98)); hip = piv.clone().add(v(0, Math.sin(beta) * legLen, Math.cos(beta) * legLen));
  pose.hips = { pos: hip, rot: rx(90 - beta / D2R) };
  pose.leg = kneesDown ? pair(k => { const kn = v(lx * k, .062, z0), sh = B.shin; const an = kn.clone().add(v(0, Math.sin(.62) * sh, -Math.cos(.62) * sh)); return { ankle: an, rot: rx(118), toe: 0, pole: v(0, -1, .25), out: 0 }; })
    : pair(k => ({ ball: v(lx * k, B.ballH, ballZ), out: 0, lift: foot, pole: v(0, -1, .3) }));
  pose.shoulderZ = hip.z + Math.cos(beta) * B.torso;
  pose.arm = arm ? arm(pose) : pair(k => ({ ik: v(handX * k, palmY + base, hands), pole: elbowPole(k), fingers: v(-.12 * k, 0, 1), palm: v(0, -1, 0), grip: .02 }));
  return pose;
}
function pushup(p, B, o = {}) {
  const base = o.base || 0, palmY = .034, top = base + palmY + B.arm * .985, low = base + .235, y = lerp(top, low, p);
  const ref = prone(B, top, { ...o, hands: 0, elbowPole: () => v(1, 0, 0) }); const hz = ref.shoulderZ - .05 + (o.reach || 0);
  return prone(B, y, { ...o, hands: hz, palmY, base, elbowPole: k => v((o.tuck ? .28 : .72) * k, .35, -.9) });
}
function supine(B, { hipY = .118, tilt = 0, shoulderY = .118, spine = {}, legs, arm, head = {} }) {
  const g = Math.asin(clamp((hipY - shoulderY) / B.torso, -.2, .9));
  return { hips: { pos: v(0, hipY, 0), rot: rx(-90 - g / D2R + tilt) }, spine, head, arm, leg: legs };
}
const footFlat = (B, z, x, out = 6) => k => ({ ball: v(x * k + Math.sin(out * D2R) * B.footL * k, B.ballH, z + B.footL), out, lift: 0, pole: v(.05 * k, 1, .35) });
const floorArms = B => pair(k => ({ ik: v((B.shoulderW + .16) * k, .038, -B.torso + B.arm * .94), pole: v(k, .1, 0), fingers: v(.05 * k, 0, 1), palm: v(0, -1, 0), grip: .03 }));
const headHands = (B, spread = 1) => pair(k => ({ at: { bone: 'head', off: v(.105 * k, .03, .0) }, pole: v(1.0 * k, .15, -.05 + .2 * (1 - spread)), palm: v(-k, 0, 0), palmSpace: 'head', grip: .12 }));
const wave = t => .5 - .5 * Math.cos(t * 2 * Math.PI);

/* id: { kind: rep | hold | cycle, tempo [down, hold, up, rest] seconds, view, props, pose(p, B, side) } */
export const MOVES = {
  squat: { kind: 'rep', tempo: [1.9, .35, 1.3, .35], view: 'front', pose: (p, B) => squat(p, B) },
  goblet_squat: { kind: 'rep', tempo: [2.0, .35, 1.3, .35], view: 'front', props: ['goblet'], pose: (p, B) => squat(p, B, { arms: 'goblet', max: 108 }) },
  sumo_squat: { kind: 'rep', tempo: [2.0, .35, 1.3, .35], view: 'front', pose: (p, B) => { const w = B.shoulderW * 1.75, knee = lerp(8, 96, p), back = B.thigh * .30 * p; return stand(B, { width: w, knee, back, lean: 14 * p, out: 38, arm: pair(k => ({ at: { bone: 'chest', off: v(.035 * k, .02, .27) }, pole: v(k, -.7, 0), palm: v(-k, 0, 0), palmSpace: 'chest', fingers: null, grip: .05 })) }); } },
  wall_sit: { kind: 'hold', view: 'side', props: ['wall'], pose: (p, B) => { const knee = 88, t = legD(B, knee), y = B.ankleH + B.shin * .998, back = B.thigh * .985; const s = stand(B, { width: B.hipW * 1.2, knee, back, arm: pair(k => ({ dir: v(.12 * k, -.72, .55), elbow: 42, pole: v(.4 * k, 0, -1), palm: v(0, -1, 0), grip: .1 })) }); s.hips.pos.y = y + B.hipDrop; return s; } },
  reverse_lunge: { kind: 'rep', alternate: true, tempo: [1.7, .3, 1.3, .4], view: 'side', pose: (p, B, side) => lunge(p, B, side) },
  split_squat: { kind: 'rep', alternate: false, tempo: [1.8, .3, 1.3, .3], view: 'side', pose: (p, B, side) => lunge(p, B, side, true) },
  side_lunge: { kind: 'rep', alternate: true, tempo: [1.7, .3, 1.3, .4], view: 'front', pose: (p, B, side) => {
    const k = side === 'L' ? 1 : -1, o = side === 'L' ? 'R' : 'L', q = ss(.15, 1, p), step = ss(0, .6, p), w = B.hipW * 1.1, far = w + B.leg * .60 * step, knee = lerp(4, 90, q), back = B.thigh * .62 * q;
    const hx = lerp(0, far - B.hipW, ss(0, 1, p) * .94), reach = (dx, r) => B.ankleH + Math.sqrt(Math.max(r * r - dx * dx - back * back, .01));
    const pose = stand(B, { width: w, lean: 30 * q, arm: pair(j => ({ at: { bone: 'chest', off: v(.03 * j, .02, .27) }, pole: v(j, -.8, .1), palm: v(-j, 0, 0), palmSpace: 'chest', fingers: null, grip: .3 })) });
    const lift = .04 * Math.sin(Math.PI * step) * (1 - q), y = Math.min(reach(Math.abs(far - B.hipW - hx), legD(B, knee)), reach(Math.abs(hx + w - B.hipW), B.leg * .997), reach(Math.abs(far - B.hipW - hx), B.leg * .997) + lift);
    pose.hips.pos.set(k * hx, y + B.hipDrop, -back); pose.leg[side].ball.set(k * (far + .02), B.ballH + lift, B.footL * .99); pose.leg[o].ball.set(-k * (w + .02), B.ballH, B.footL * .99); return pose; } },
  glute_bridge: { kind: 'rep', tempo: [1.3, .6, 1.5, .4], view: 'side', props: ['mat'], pose: (p, B) => {
    const sy = .118, top = .118 + B.torso * Math.sin(27 * D2R), hipY = lerp(.112, top, p), z = Math.cos(Math.asin((hipY - sy) / B.torso)) * B.torso - B.torso, dA = legD(B, 104), az = Math.sqrt(dA * dA - (.112 - B.ankleH) ** 2);
    const s = supine(B, { hipY, shoulderY: sy, legs: pair(footFlat(B, az, B.hipW * 1.05)), arm: floorArms(B), head: { world: rx(-88) } }); s.hips.pos.z = z; return s; } },
  calf_raise: { kind: 'rep', tempo: [1.0, .5, 1.3, .3], view: 'side', pose: (p, B) => stand(B, { lift: 34 * p, knee: 3, width: B.hipW, arm: pair(k => armDown(k, { dir: v(.30 * k, -1, .05) })) }) },
  hip_hinge: { kind: 'rep', tempo: [2.0, .3, 1.4, .35], view: 'side', pose: (p, B) => { const lean = 72 * p; return stand(B, { width: B.hipW * 1.1, knee: lerp(6, 22, p), back: B.thigh * .42 * p, lean, spine: { bend: -2 }, head: { world: rx(lean * .72) }, arm: pair(k => ({ at: { bone: 'hips', off: v((B.hipW + .075) * k, .055, .03) }, pole: v(k, 0, -.8), palm: v(-k, 0, 0), palmSpace: 'hips', grip: .15 })) }); } },
  romanian_deadlift: { kind: 'rep', tempo: [2.1, .3, 1.4, .35], view: 'side', props: ['dumbbells'], pose: (p, B) => { const lean = 70 * p; return stand(B, { width: B.hipW * 1.05, knee: lerp(6, 24, p), back: B.thigh * .42 * p, lean, spine: { bend: -2 }, head: { world: rx(lean * .72) }, arm: pair(k => ({ dir: v(.07 * k, -1, lerp(.10, .02, p)), world: true, elbow: 5, pole: v(.6 * k, 0, -1), palm: v(0, -.05, -1), grip: 1 })) }); } },
  pushup: { kind: 'rep', tempo: [1.7, .25, 1.1, .3], view: 'side', props: ['mat'], pose: (p, B) => pushup(p, B) },
  knee_pushup: { kind: 'rep', tempo: [1.7, .25, 1.1, .3], view: 'side', props: ['mat'], pose: (p, B) => pushup(p, B, { kneesDown: true }) },
  close_pushup: { kind: 'rep', tempo: [1.9, .25, 1.2, .3], view: 'side', props: ['mat'], pose: (p, B) => pushup(p, B, { handX: B.shoulderW * .80, tuck: true, reach: -.02 }) },
  incline_pushup: { kind: 'rep', tempo: [1.7, .25, 1.1, .3], view: 'side', props: ['bench'], pose: (p, B) => pushup(p, B, { base: .42, foot: 58, headUp: 8 }) },
  pike_pushup: { kind: 'rep', tempo: [1.8, .25, 1.2, .3], view: 'side', props: ['mat'], pose: (p, B) => {
    const f = 40 * D2R, ankY = B.ballH + Math.sin(f) * B.footL + Math.cos(f) * (B.ankleH - B.ballH), ankZ = -Math.cos(f) * B.footL + Math.sin(f) * (B.ankleH - B.ballH), leg = B.leg * .99;
    const at = q => { const y = ankY + leg * lerp(.90, .60, q), z = ankZ + Math.sqrt(Math.max(leg * leg - (y - ankY) ** 2, 0)), lean = lerp(134, 136, q) * D2R; return { y, z, lean, sy: y + Math.cos(lean) * B.torso, sz: z + Math.sin(lean) * B.torso }; };
    const t = at(0), c = at(p), hz = t.sz + Math.sqrt(Math.max((B.arm * .985) ** 2 - (t.sy - .034) ** 2, .0025));
    return { hips: { pos: v(0, c.y, c.z), rot: rx(c.lean / D2R) }, spine: { bend: 0 }, head: { pitch: 2 }, arm: pair(k => ({ ik: v(B.shoulderW * 1.25 * k, .034, hz), pole: v(.8 * k, .1, -.7), fingers: v(-.12 * k, 0, 1), palm: v(0, -1, 0), grip: .02 })), leg: pair(k => ({ ball: v(B.hipW * k, B.ballH, 0), out: 2, lift: 40, pole: v(0, -.2, 1) })) }; } },
  plank: { kind: 'hold', view: 'side', props: ['mat'], pose: (p, B) => { const y = B.upper + .062; return prone(B, y, { headUp: 6, arm: s => pair(k => ({ ik: v(B.shoulderW * .80 * k, .046, s.shoulderZ + B.fore * .99), pole: v(.12 * k, -1, -.15), fingers: v(-.12 * k, 0, 1), palm: v(-.75 * k, -.6, 0), grip: .75 })) }); } },
  shoulder_tap: { kind: 'rep', alternate: true, tempo: [.7, .2, .7, .25], view: 'front', props: ['mat'], pose: (p, B, side) => { const s = pushup(0, B, { handX: B.shoulderW * 1.05 }), a = s.arm[side], k = side === 'L' ? 1 : -1, to = v(-B.shoulderW * .72 * k, a.ik.y + B.arm * .84, a.ik.z + .06); a.ik.lerp(to, p).add(v(0, -.05 * Math.sin(p * Math.PI), .05 * Math.sin(p * Math.PI))); a.fingers = v(-.12 * k, 0, 1).lerp(v(-k, .35, .2), p); a.palm = v(0, -1, 0).lerp(v(-.3 * k, 1, -.2), p); s.hips.pos.x -= .02 * k * p; return s; } },
  mountain_climber: { kind: 'rep', alternate: true, tempo: [.42, .05, .42, .06], view: 'side', props: ['mat'], pose: (p, B, side) => {      // hips a little higher than a plank, so the driving knee clears the floor
    const f = 66 * D2R, ay = B.ballH + Math.sin(f) * B.footL + Math.cos(f) * (B.ankleH - B.ballH), az = -Math.cos(f) * B.footL + Math.sin(f) * (B.ankleH - B.ballH), hy = B.thigh + .085, hz = az + Math.sqrt((B.leg * .985) ** 2 - (hy - ay) ** 2), sy = .034 + B.arm * .985, dz = Math.sqrt(B.torso ** 2 - (sy - hy) ** 2), lx = B.hipW * .75;
    const pose = { hips: { pos: v(0, hy, hz), rot: rx(90 - Math.atan2(sy - hy, dz) / D2R) }, spine: { bend: 6 * p }, head: { pitch: -10 }, arm: pair(k => ({ ik: v(B.shoulderW * 1.12 * k, .034, hz + dz), pole: v(.6 * k, .35, -.9), fingers: v(-.12 * k, 0, 1), palm: v(0, -1, 0), grip: .02 })), leg: pair(k => ({ ball: v(lx * k, B.ballH, 0), out: 0, lift: 66, pole: v(0, -1, .3) })) };
    if (p > 0) { const l = pose.leg[side], back = Math.PI - Math.asin((hy - ay) / (B.leg * .985)), th = lerp(back, Math.PI * .5 - .85, p), kn = lerp(3, 116, ss(0, .75, p)) * D2R, k = side === 'L' ? 1 : -1;   // thigh swings from behind to in front while the knee folds
      const kx = v(lx * k, hy - Math.sin(th) * B.thigh, hz + Math.cos(th) * B.thigh), sh = th + kn; l.ball = null; l.ankle = v(lx * k, Math.max(kx.y - Math.sin(sh) * B.shin, B.ankleH + .02), kx.z + Math.cos(sh) * B.shin); l.rot = rx(lerp(66, 40, p)); l.toe = lerp(66, 10, p); l.pole = kx.clone().sub(v(lx * k, hy, hz)); }
    return pose; } },
  curl: { kind: 'rep', tempo: [1.2, .3, 1.8, .3], view: 'front', props: ['dumbbells'], pose: (p, B) => stand(B, { knee: 7, arm: pair(k => ({ dir: v(.14 * k, -1, lerp(.0, .16, p)), elbow: lerp(10, 136, p), pole: v(.12 * k, 0, -1), palm: v(-.15 * k, lerp(.1, .2, p), lerp(1, -1, p)).add(v(0, Math.sin(p * Math.PI), 0)), palmSpace: 'chest', grip: 1 })) }) },
  hammer_curl: { kind: 'rep', tempo: [1.2, .3, 1.8, .3], view: 'front', props: ['dumbbells'], pose: (p, B) => stand(B, { knee: 7, arm: pair(k => ({ dir: v(.14 * k, -1, lerp(.0, .16, p)), elbow: lerp(10, 132, p), pole: v(.12 * k, 0, -1), palm: v(-k, 0, 0), palmSpace: 'chest', grip: 1 })) }) },
  shoulder_press: { kind: 'rep', tempo: [1.2, .25, 1.8, .3], view: 'front', props: ['dumbbells'], pose: (p, B) => { const s = stand(B, { knee: 7 }), sy = s.hips.pos.y + B.torso, sw = B.shoulderW; s.arm = pair(k => ({ ik: v(lerp(sw * 1.62, sw * .92, ss(0, 1, p)) * k, lerp(sy + .045, sy + .055 + B.arm * .985, p), lerp(.085, .02, p) + s.hips.pos.z), pole: v(.85 * k, -.55, .35), fingers: v(0, 1, 0), palm: v(0, 0, 1), grip: 1 })); return s; } },
  lateral_raise: { kind: 'rep', tempo: [1.2, .3, 1.8, .3], view: 'front', props: ['dumbbells'], pose: (p, B) => stand(B, { knee: 7, arm: pair(k => { const e = lerp(9, 86, p) * D2R; return { dir: v(Math.sin(e) * k, -Math.cos(e), .16), elbow: 16, pole: v(.2 * k, lerp(0, .25, p), -1), palm: v(-Math.cos(e) * k, -Math.sin(e), 0), palmSpace: 'chest', grip: 1 }; }) }) },
  row: { kind: 'rep', tempo: [1.1, .3, 1.7, .3], view: 'side', props: ['dumbbells'], pose: (p, B) => { const lean = 58, s = stand(B, { width: B.hipW * 1.15, knee: 28, back: B.thigh * .36, lean, spine: { bend: -2 }, head: { world: rx(38) } }); const q = p; s.arm = pair(k => ({ dir: v(lerp(.10, .30, q) * k, lerp(-1, .06, q), lerp(.10, -.95, q)), elbow: lerp(5, 98, q), pole: v(.25 * k, lerp(0, 1, q), lerp(-1, .1, q)), world: true, palm: v(-k, 0, 0), grip: 1 })); return s; } },
  triceps_extension: { kind: 'rep', tempo: [1.9, .25, 1.2, .3], view: 'side', props: ['goblet'], pose: (p, B) => stand(B, { knee: 7, arm: pair(k => ({ dir: v(.13 * k, 1, .13), elbow: lerp(12, 118, p), pole: v(.32 * k, 0, 1), palm: v(-k, 0, -.3), palmSpace: 'chest', grip: .55 })) }) },
  superman: { kind: 'rep', tempo: [1.2, .7, 1.4, .4], view: 'side', props: ['mat'], pose: (p, B) => ({ hips: { pos: v(0, .130, 0), rot: rx(90) }, spine: { bend: -4 - 26 * p }, head: { pitch: lerp(-3, -10, p) }, arm: pair(k => ({ dir: v(.22 * k, 1, lerp(.04, -.10, p)), elbow: 8, pole: v(k, 0, -.3), palm: v(0, 0, 1), palmSpace: 'chest', grip: .05 })), leg: pair(k => { const a = lerp(-.02, .26, p), an = v((B.hipW + .02) * k, .118 + Math.sin(a) * B.leg, -Math.cos(a) * B.leg * .9985); return { ankle: an, rot: rx(152), toe: 0, pole: v(0, -1, 0), out: 0 }; }) }) },
  bird_dog: { kind: 'rep', alternate: true, tempo: [1.4, .7, 1.4, .3], view: 'side', props: ['mat'], pose: (p, B, side) => { const o = side === 'L' ? 'R' : 'L', hy = B.thigh * .985 + .062, sy = B.arm * .97 + .034, g = Math.asin((sy - hy) / B.torso), s = { hips: { pos: v(0, hy, 0), rot: rx(90 - g / D2R) }, spine: { bend: 0 }, head: { pitch: -8 } }; const sz = Math.cos(g) * B.torso;
    s.arm = pair(k => ({ ik: v(B.shoulderW * k, .034, sz), pole: v(.3 * k, 0, -1), fingers: v(-.1 * k, 0, 1), palm: v(0, -1, 0), grip: .03 })); s.leg = pair(k => { const kn = v(B.hipW * k, .062, 0); return { ankle: kn.clone().add(v(0, .012, -B.shin * .995)), rot: rx(160), toe: 0, pole: v(0, -1, .1), out: 0 }; });
    const a = s.arm[side], k = side === 'L' ? 1 : -1; a.ik.lerp(v(B.shoulderW * .95 * k, sy + .05, sz + B.arm * .97), p).add(v(0, .10 * Math.sin(p * Math.PI), .03 * Math.sin(p * Math.PI))); a.palm = v(0, -1, 0).lerp(v(-k, -.2, 0), p); a.fingers = v(-.1 * k, -.5 * Math.sin(p * Math.PI), 1);
    const l = s.leg[o], kk = -k; l.ankle.lerp(v(B.hipW * kk, hy + .02, -B.leg * .985), p).add(v(0, .06 * Math.sin(p * Math.PI), 0)); l.rot = rx(lerp(160, 100, p)); return s; } },
  crunch: { kind: 'rep', tempo: [1.2, .4, 1.5, .3], view: 'side', props: ['mat'], pose: (p, B) => { const dA = legD(B, 100), az = Math.sqrt(dA * dA - (.112 - B.ankleH) ** 2); return supine(B, { hipY: .112, shoulderY: .118, tilt: 6 * p, spine: { bend: lerp(0, 46, p) }, legs: pair(footFlat(B, az, B.hipW * 1.1)), arm: headHands(B), head: { pitch: lerp(4, 12, p) } }); } },
  dead_bug: { kind: 'rep', alternate: true, tempo: [1.6, .4, 1.5, .3], view: 'side', props: ['mat'], pose: (p, B, side) => { const o = side === 'L' ? 'R' : 'L'; const s = supine(B, { hipY: .112, shoulderY: .118, spine: { bend: 2 }, head: { pitch: 4 }, arm: pair(k => ({ dir: v(.06 * k, 0, 1), elbow: 6, pole: v(k, -.4, 0), palm: v(-k, 0, 0), palmSpace: 'chest', grip: .06 })), legs: pair(k => ({ ankle: v(B.hipW * k, .112 + B.thigh * .985, B.shin * .985), rot: rx(-22), toe: 0, pole: v(0, 1, -.35), out: 2 })) });
    const k = side === 'L' ? 1 : -1; s.arm[side].dir = v(.06 * k, Math.sin(p * 80 * D2R), Math.cos(p * 80 * D2R)); const l = s.leg[o]; l.ankle = v(B.hipW * -k, lerp(.112 + B.thigh * .985, .135, p), lerp(B.shin * .985, B.leg * .975, p)); l.rot = rx(lerp(-22, -42, p)); return s; } },
  russian_twist: { kind: 'rep', alternate: true, tempo: [.8, .15, .8, .1], view: 'front', props: ['mat'], pose: (p, B, side) => { const k = side === 'L' ? 1 : -1, dA = legD(B, 92), az = Math.sqrt(dA * dA - (.112 - B.ankleH) ** 2); return { hips: { pos: v(0, .112, 0), rot: rx(-38) }, spine: { bend: 16, twist: 44 * k * p }, head: { world: ry(20 * k * p), pitch: 4 }, arm: pair(j => ({ at: { bone: 'chest', off: v(.03 * j, .01, .33) }, pole: v(j, -.8, 0), palm: v(-j, 0, 0), palmSpace: 'chest', fingers: null, grip: .5 })), leg: pair(footFlat(B, az, B.hipW * 1.05)) }; } },
  side_plank: { kind: 'hold', view: 'front', props: ['mat'], pose: (p, B) => sidePlank(B) },
  jumping_jack: { kind: 'cycle', period: 1.15, view: 'front', pose: (c, B) => { const w = wave(c), j = Math.abs(Math.sin(c * 2 * Math.PI)), width = lerp(B.hipW * .95, B.hipW * 2.5, w), h = .045 * j, e = lerp(8, 164, w) * D2R; const s = stand(B, { width, knee: 9 + 14 * (1 - j), out: 10, lift: 20 * j, arm: pair(k => ({ dir: v(Math.sin(e) * k, -Math.cos(e), .10), elbow: 16, pole: v(.1 * k, 0, -1), palm: v(-Math.cos(e) * k, -Math.sin(e), .0), palmSpace: 'chest', grip: .08 })) }); s.hips.pos.y += h; for (const x of 'LR') s.leg[x].ball.y += h; return s; } },
  high_knees: { kind: 'cycle', period: .95, view: 'side', pose: (c, B) => march(c, B, 82, 14, .025) },
  march: { kind: 'cycle', period: 1.5, view: 'side', pose: (c, B) => march(c, B, 66, 3, 0) },
  arm_circles: { kind: 'cycle', period: 1.7, view: 'front', pose: (c, B) => stand(B, { arm: pair(k => { const a = c * 2 * Math.PI, r = .34; return { dir: v(k, .12 + Math.sin(a) * r, -Math.cos(a) * r), elbow: 6, pole: v(0, 0, -1), palm: v(0, -1, 0), palmSpace: 'chest', grip: .05 }; }) }) },
  side_bend: { kind: 'rep', alternate: true, tempo: [1.6, 1.0, 1.4, .3], view: 'front', pose: (p, B, side) => { const k = side === 'L' ? 1 : -1; const s = stand(B, { width: B.shoulderW * .95, spine: { side: -26 * k * p }, head: { world: rz(12 * k * p) } }); s.arm[side] = mixArm(armDown(k), { dir: v(-.22 * k, 1, .05), elbow: 26, pole: v(k, .2, .1), palm: v(-k, 0, 0), grip: .08 }, 1); if (p < 1) { const e = lerp(8, 172, ss(0, .8, p)) * D2R; s.arm[side].dir = v(Math.sin(e) * k - .20 * k * p, -Math.cos(e), .10); s.arm[side].elbow = lerp(14, 26, p); } const o = side === 'L' ? 'R' : 'L'; s.arm[o] = { at: { bone: 'hips', off: v(-(B.hipW + .08) * k, .06, .02) }, pole: v(-k, 0, -.5), palm: v(k, 0, 0), palmSpace: 'hips', grip: .12 }; return s; } },
  forward_fold: { kind: 'rep', tempo: [2.2, 2.4, 2.0, .5], view: 'side', pose: (p, B) => stand(B, { width: B.hipW * 1.05, knee: lerp(4, 16, p), back: B.thigh * .30 * p, lean: 74 * p, spine: { bend: 46 * p }, head: { world: rx(132 * p) }, arm: pair(k => mixArm(armDown(k), { dir: v(.07 * k, -1, .06), elbow: 8, pole: v(.4 * k, 0, -1), palm: v(-k, 0, 0), grip: .08 }, 1)).L ? pair(k => ({ dir: v(.09 * k, -1, .05 + .10 * p), world: true, elbow: 10, pole: v(.4 * k, 0, -1), palm: v(-k, 0, -.2), grip: .08 })) : null }) },
  quad_stretch: { kind: 'hold', alternate: true, view: 'side', pose: (p, B, side) => { const k = side === 'L' ? 1 : -1, o = side === 'L' ? 'R' : 'L', s = stand(B, { knee: 5, width: B.hipW * .9, lean: 3 }); s.hips.pos.x = -k * B.hipW * .55; s.leg[o].ball.x = -k * (B.hipW * 1.0); const kn = v(k * B.hipW * .5, s.hips.pos.y - B.thigh * .99, s.hips.pos.z - .01); const an = kn.clone().add(v(0, B.shin * Math.cos(24 * D2R), -B.shin * Math.sin(24 * D2R))); s.leg[side] = { ankle: an, rot: rx(188), toe: 0, pole: v(0, -.6, 1), out: 0 }; s.arm[side] = { ik: an.clone().add(v(.02 * k, .075, -.028)), pole: v(.25 * k, .1, -1), palm: v(0, -.2, 1), grip: .55 }; s.arm[o] = { dir: v(-1 * k, -.12, .25), elbow: 14, pole: v(0, 0, -1), palm: v(0, -1, 0), palmSpace: 'chest', grip: .05 }; return s; } },
  chest_stretch: { kind: 'rep', tempo: [1.8, 2.2, 1.6, .4], view: 'side', pose: (p, B) => stand(B, { spine: { bend: -9 * p }, head: { pitch: -5 * p }, arm: pair(k => ({ dir: v(lerp(.16, .30, p) * k, lerp(-1, -.78, p), lerp(-.12, -.72, p)), elbow: 8, pole: v(.8 * k, 0, -.5), palm: v(-k, 0, 0), palmSpace: 'chest', grip: .4 })) }) },
  hip_flexor_stretch: { kind: 'hold', alternate: true, view: 'side', props: ['mat'], pose: (p, B, side) => { const s = lunge(.93, B, side, true); s.hips.pos.z += .03; s.hips.rot = rx(-2); return s; } },
  cobra: { kind: 'rep', tempo: [1.8, 2.4, 1.8, .5], view: 'side', props: ['mat'], pose: (p, B) => { const s = { hips: { pos: v(0, .134, 0), rot: rx(90 - 8 * p) }, spine: { bend: lerp(-4, -46, p) }, head: { pitch: lerp(-5, -12, p) } }; s.arm = pair(k => ({ ik: v(B.shoulderW * 1.16 * k, .034, B.torso - B.fore * .70), pole: v(.35 * k, .5, -1), fingers: v(-.08 * k, 0, 1), palm: v(0, -1, 0), grip: .03 })); s.leg = pair(k => ({ ankle: v((B.hipW + .01) * k, .100, -B.leg * .9992), rot: rx(160), toe: 0, pole: v(0, -1, 0), out: 0 })); return s; } },
  idle: { kind: 'cycle', period: 4.6, view: 'front', pose: (c, B) => { const w = Math.sin(c * 2 * Math.PI); return stand(B, { width: B.hipW * 1.25, knee: 5, out: 12, spine: { side: w * .7, twist: w * .8 }, head: { yaw: w * 2, pitch: 1 }, arm: pair(k => armDown(k, { dir: v(.15 * k, -1, .03), elbow: 20 + w * 1.5, grip: .34 })) }); } },
  explain: { kind: 'cycle', period: 3.4, view: 'front', pose: (c, B) => { const w = wave(c); return stand(B, { width: B.hipW * 1.25, knee: 5, out: 12, head: { yaw: 4 * w, pitch: 2 }, arm: { L: { dir: v(.30, -1, .20), elbow: lerp(74, 96, w), pole: v(.3, 0, -1), palm: v(-.35, 1, .1), palmSpace: 'chest', grip: .12 }, R: armDown(-1, { dir: v(-.15, -1, .03), elbow: 20, grip: .34 }) } }); } },
  celebrate: { kind: 'cycle', period: 1.5, view: 'front', pose: (c, B) => { const w = wave(c); return stand(B, { width: B.shoulderW * .9, knee: lerp(16, 4, w), head: { pitch: -8 }, arm: pair(k => ({ dir: v(.42 * k, 1, .10), elbow: lerp(52, 24, w), pole: v(k, -.3, .2), palm: v(-k * .2, 0, 1), palmSpace: 'chest', grip: 1 })) }); } },
  ready: { kind: 'cycle', period: 4.2, view: 'front', pose: (c, B) => { const w = Math.sin(c * 2 * Math.PI); return stand(B, { width: B.shoulderW * .85, knee: 7, out: 12, head: { yaw: w * 2 }, arm: pair(k => ({ at: { bone: 'hips', off: v((B.hipW + .085) * k, .075 + w * .002, .035) }, pole: v(k, .1, -.55), palm: v(-k, 0, 0), palmSpace: 'hips', fingers: null, grip: .25 })) }); } }
};

function lunge(p, B, side, fixed = false) {
  const o = side === 'L' ? 'R' : 'L', k = side === 'L' ? 1 : -1, x = B.hipW * 1.02, step = fixed ? 1 : ss(0, .6, p), q = fixed ? p : ss(.18, 1, p);
  const front = 0, kneeF = lerp(fixed ? 10 : 5, 92, q), a = kneeF * .07 * D2R, t = (kneeF - kneeF * .07) * D2R, hz = B.shin * Math.sin(a) - B.thigh * Math.sin(t) * .97, hyL = B.ankleH + B.shin * Math.cos(a) + B.thigh * Math.cos(t);
  const hz0 = fixed ? -(B.thigh * .52) : 0, hipZ = fixed ? lerp(hz0, hz, q) : hz * lerp(.35, 1, q) * step;
  const d = legD(B, kneeF), y = Math.min(hyL + .02, B.ankleH + Math.sqrt(Math.max(d * d - hipZ * hipZ, .01)));
  const lift = 74 * step, L = lift * D2R, backZ = -(B.thigh * .97 + B.thigh * .16 + B.shin * .90) + B.footL * .5; const ball = v(x * -k * .95, B.ballH + (fixed ? 0 : .08 * Math.sin(Math.PI * clamp(step, 0, 1)) * (1 - q)), lerp(B.footL, backZ, step));
  const pose = stand(B, { width: x }); pose.hips = { pos: v(0, y + B.hipDrop, front + hipZ), rot: rx(9 * q) }; pose.spine = { bend: -2 * q }; pose.head = { world: new Q(), pitch: 3 * q };
  pose.leg[side] = { ball: v(x * k + .008 * k, B.ballH, B.footL), out: 5, lift: 0 }; pose.leg[o] = { ball, out: 3, lift, pole: v(0, -.55, 1) };
  // keep the back leg inside its reach
  const an = Math.sin(L) * B.footL + Math.cos(L) * (B.ankleH - B.ballH) + ball.y, az = ball.z - Math.cos(L) * B.footL + Math.sin(L) * (B.ankleH - B.ballH), dz = pose.hips.pos.z - az, maxY = an + Math.sqrt(Math.max((B.leg * .996) ** 2 - dz * dz, .01)); pose.hips.pos.y = Math.min(pose.hips.pos.y, maxY);
  if (fixed && p > 0 && p < 1 && !lunge.busy) { lunge.busy = true; pose.hips.pos.y = Math.min(maxY, lerp(lunge(0, B, side, true).hips.pos.y, lunge(1, B, side, true).hips.pos.y, p)); lunge.busy = false; }
  pose.arm = pair(j => ({ at: { bone: 'hips', off: v((B.hipW + .085) * j, .075, .035) }, pole: v(j, .1, -.55), palm: v(-j, 0, 0), palmSpace: 'hips', grip: .25 }));
  return pose;
}
function march(c, B, height, lift, hop) {
  const l = Math.max(0, Math.sin(c * 2 * Math.PI)), r = Math.max(0, -Math.sin(c * 2 * Math.PI)), s = stand(B, { width: B.hipW * .95, knee: 6, lean: 3 }), swing = Math.sin(c * 2 * Math.PI); s.hips.pos.y += hop * Math.abs(swing) - .004;
  for (const [n, u, k] of [['L', l, 1], ['R', r, -1]]) { const e = ss(0, 1, u), th = e * height * D2R, H = v(B.hipW * k, s.hips.pos.y - B.hipDrop, s.hips.pos.z), kn = H.clone().add(v(0, -Math.cos(th) * B.thigh, Math.sin(th) * B.thigh)), sh = th * .16; const g = s.leg[n].ball.clone(), an = kn.clone().add(v(0, -Math.cos(sh) * B.shin, -Math.sin(sh) * B.shin)); if (e > .001) { const f = lift * D2R; s.leg[n] = { ankle: v(0, B.ankleH, 0).setX(g.x - .01 * k).lerp(an, ss(0, .35, e)), rot: rx(lerp(0, 16, e)), out: 4, toe: 0, pole: v(0, 0, 1) }; } else if (hop) { s.leg[n].ball.y += hop * Math.abs(swing) * .8; } }
  s.arm = pair(k => { const a = -swing * k * 38 * D2R; return { dir: v(.13 * k, -Math.cos(a), Math.sin(a)), elbow: 82, pole: v(.15 * k, 0, -1), palm: v(-k, 0, 0), palmSpace: 'chest', grip: .7 }; }); return s;
}
function sidePlank(B) {              // lying on the right side, propped on the right forearm
  const base = .076, L = B.leg + B.torso; let g = .2; for (let i = 0; i < 12; i++) g = Math.asin(clamp((B.upper + .062 + B.shoulderW * Math.cos(g) * .92 - base) / L, 0, .7)); const rot = rz(90 - g / D2R), dir = v(0, 1, 0).applyQuaternion(rot), right = v(-1, 0, 0).applyQuaternion(rot);
  const hip = v(L * .5 * Math.cos(g), base + .02, 0).addScaledVector(dir, B.leg * .992);
  const pose = { hips: { pos: hip, rot }, spine: {}, head: {}, leg: pair(k => { const H = hip.clone().addScaledVector(right, -B.hipW * k), an = H.clone().addScaledVector(dir, -B.leg * .985); an.addScaledVector(right, B.hipW * k * .55); return { ankle: an, rot: rot.clone(), toe: 0, pole: v(0, 0, 1), out: 0 }; }) };
  const S = hip.clone().addScaledVector(dir, B.torso).addScaledVector(right, B.shoulderW);
  pose.arm = { R: { ik: v(S.x + .01, .048, B.fore * .985), pole: v(.05, -1, -.2), fingers: v(0, 0, 1), palm: v(0, -1, 0), grip: .3 }, L: { dir: v(1, .05, .05), elbow: 6, pole: v(0, 0, -1), palm: v(0, 0, 1), palmSpace: 'chest', grip: .05 } };
  return pose;
}

/** Time to phase, with the slow lowering and controlled return a coach would ask for. */
export function phaseAt(move, t) {
  if (move.kind === 'cycle') { const n = t / move.period; return { p: n % 1, rep: Math.floor(n), side: 'L', len: move.period }; }
  if (move.kind === 'hold') return { p: 1, rep: 0, side: 'L', len: 1 };
  const [a, b, c, d] = move.tempo, len = a + b + c + d, rep = Math.floor(t / len), u = t - rep * len, side = move.alternate && rep % 2 ? 'R' : 'L';
  const p = u < a ? ss(0, a, u) : u < a + b ? 1 : u < a + b + c ? 1 - ss(0, c, u - a - b) : 0; return { p, rep, side, len, stage: u < a ? 'down' : u < a + b ? 'hold' : u < a + b + c ? 'up' : 'rest' };
}
