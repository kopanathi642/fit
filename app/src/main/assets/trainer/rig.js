// Skeleton solver: turns a readable pose description into joint rotations.
// Limbs are solved with two-bone inverse kinematics, so planted hands and feet never slide or float.
import * as THREE from './three.module.min.js';
const V3 = THREE.Vector3, Q = THREE.Quaternion, M4 = THREE.Matrix4;
export const v = (x, y, z) => new V3(x, y, z);
export const D2R = Math.PI / 180;
const X = v(1, 0, 0), Y = v(0, 1, 0), Z = v(0, 0, 1);
export const rx = d => new Q().setFromAxisAngle(X, d * D2R);
export const ry = d => new Q().setFromAxisAngle(Y, d * D2R);
export const rz = d => new Q().setFromAxisAngle(Z, d * D2R);
export const mulq = (...q) => q.reduce((a, b) => a.clone().multiply(b));
const m4 = new M4();
function frame(dir, side) {            // orthonormal frame: x = side (orthogonalised), y = dir
  const y = dir.clone().normalize(), x = side.clone().addScaledVector(y, -side.dot(y));
  if (x.lengthSq() < 1e-8) x.set(1, 0, 0).addScaledVector(y, -y.x);
  x.normalize(); const z = new V3().crossVectors(x, y);
  return new Q().setFromRotationMatrix(m4.makeBasis(x, y, z));
}
const between = (d, s, d0, s0) => frame(d, s).multiply(frame(d0, s0).invert());
function twistAngle(q, axis) {          // rotation of q around axis, in radians
  const p = q.x * axis.x + q.y * axis.y + q.z * axis.z;
  let a = 2 * Math.atan2(p, q.w); if (a > Math.PI) a -= 2 * Math.PI; if (a < -Math.PI) a += 2 * Math.PI; return a;
}

export class Rig {
  constructor(boneDefs) {
    this.defs = boneDefs; this.names = boneDefs.map(b => b.name);
    this.bones = boneDefs.map(b => { const o = new THREE.Bone(); o.name = b.name; return o; });
    this.map = {}; boneDefs.forEach((b, i) => { this.map[b.name] = this.bones[i]; if (b.parent >= 0) this.bones[b.parent].add(this.bones[i]); });
    this.root = this.bones[0]; this.R = {}; this.P = {}; this.J = {};
    this.skeleton = new THREE.Skeleton(this.bones, this.bones.map(() => new M4()));
  }
  // joints: name -> rest position in metres
  setRest(joints) {
    this.J = joints; const J = joints;
    this.defs.forEach((b, i) => {
      const p = J[b.name].clone(); if (b.parent >= 0) p.sub(J[this.defs[b.parent].name]);
      this.bones[i].position.copy(p); this.skeleton.boneInverses[i].makeTranslation(-J[b.name].x, -J[b.name].y, -J[b.name].z);
    });
    const len = (a, b) => J[a].distanceTo(J[b]);
    const B = this.B = { J, thigh: len('upperleg.L', 'lowerleg.L'), shin: len('lowerleg.L', 'foot.L'), upper: len('upperarm.L', 'lowerarm.L'), fore: len('lowerarm.L', 'hand.L'),
      hipW: J['upperleg.L'].x, shoulderW: J['upperarm.L'].x, ankleH: J['foot.L'].y, ballH: J['toes.L'].y, footL: J['toes.L'].z - J['foot.L'].z,
      hipY: J.hips.y, hipDrop: J.hips.y - J['upperleg.L'].y, palm: len('hand.L', 'finger3-1.L') };
    B.leg = B.thigh + B.shin; B.arm = B.upper + B.fore; B.torso = J['upperarm.L'].y - J.hips.y; B.height = J.head.y * 1.12;
    this.rest = {};
    for (const s of ['L', 'R']) {
      const k = s === 'L' ? 1 : -1, r = this.rest[s] = {};
      const S = J[`upperarm.${s}`], E = J[`lowerarm.${s}`], W = J[`hand.${s}`], F = J[`finger3-1.${s}`];
      r.u = E.clone().sub(S).normalize(); r.f = W.clone().sub(E).normalize(); r.h = new V3().crossVectors(r.u, r.f).normalize();
      r.hd = F.clone().sub(W).normalize();
      const across = J[`finger2-1.${s}`].clone().sub(J[`finger5-1.${s}`]);
      r.pn = new V3().crossVectors(r.hd, across).multiplyScalar(k).normalize();
      const H = J[`upperleg.${s}`], K = J[`lowerleg.${s}`], A = J[`foot.${s}`];
      r.lu = K.clone().sub(H).normalize(); r.lf = A.clone().sub(K).normalize();
      r.lh = new V3().crossVectors(v(.05 * k, 0, 1), v(0, -1, 0)).normalize();
      const T = J[`toes.${s}`].clone().sub(A); r.toeYaw = Math.atan2(T.x * k, T.z) / D2R;
    }
  }
  _fk(name, parent) { return this.P[name] = this.J[name].clone().sub(this.J[parent]).applyQuaternion(this.R[parent]).add(this.P[parent]); }
  _two(S, T, a, b, pole) {
    const st = T.clone().sub(S); let d = st.length(); const m = st.clone().divideScalar(d || 1);
    d = Math.min(Math.max(d, Math.abs(a - b) + .01), (a + b) * .9995);
    const o = pole.clone().addScaledVector(m, -pole.dot(m)); if (o.lengthSq() < 1e-8) o.set(0, 0, 1).addScaledVector(m, -m.z); o.normalize();
    const x = (a * a - b * b + d * d) / (2 * d), y = Math.sqrt(Math.max(a * a - x * x, 0));
    const mid = S.clone().addScaledVector(m, x).addScaledVector(o, y), end = S.clone().addScaledVector(m, d);
    return { mid, end, h: new V3().crossVectors(o, m).normalize(), miss: end.distanceTo(T) };
  }
  /** Pose fields are documented in moves.js. Returns the largest reach error in metres. */
  apply(p) {
    const { R, P, J, B } = this; let miss = 0;
    R.hips = p.hips.rot.clone(); P.hips = p.hips.pos.clone();
    const sp = p.spine || {}, part = (k) => mulq(ry((sp.twist || 0) * k), rx((sp.bend || 0) * k), rz(-(sp.side || 0) * k));
    this._fk('spine1', 'hips'); R.spine1 = R.hips.clone().multiply(part(.34));
    this._fk('spine2', 'spine1'); R.spine2 = R.spine1.clone().multiply(part(.36));
    this._fk('chest', 'spine2'); R.chest = R.spine2.clone().multiply(mulq(part(.3), rx(-(p.breath || 0) * 1.2)));
    this._fk('neck', 'chest'); const hd = p.head || {};
    const local = mulq(ry(hd.yaw || 0), rx(hd.pitch || 0), rz(-(hd.roll || 0)));
    const target = hd.world ? hd.world.clone().multiply(local) : R.chest.clone().multiply(local);
    R.neck = R.chest.clone().slerp(target, .5); this._fk('head', 'neck'); R.head = target;
    this._fk('jaw', 'head'); R.jaw = R.head.clone().multiply(rx((p.jaw || 0) * 7));
    for (const s of ['L', 'R']) { this._fk(`lid.${s}`, 'head'); R[`lid.${s}`] = R.head.clone().multiply(rx((p.blink || 0) * 27)); }
    for (const s of ['L', 'R']) {
      const k = s === 'L' ? 1 : -1, r = this.rest[s], a = p.arm[s];
      // shoulder girdle follows the arm, as a real one does
      this._fk(`clavicle.${s}`, 'chest'); const chestInv = R.chest.clone().invert();
      const S0 = J[`upperarm.${s}`].clone().sub(J.chest).applyQuaternion(R.chest).add(P.chest);
      if (a.at) a.ik = a.at.off.clone().applyQuaternion(R[a.at.bone]).add(P[a.at.bone]);
      let aim = a.ik ? a.ik.clone().sub(S0).normalize().applyQuaternion(chestInv) : a.world ? a.dir.clone().normalize().applyQuaternion(chestInv) : a.dir.clone().normalize();
      const elev = Math.acos(THREE.MathUtils.clamp(-aim.y, -1, 1)) / D2R;
      const up = (a.shrug || 0) + Math.max(0, elev - 35) * .2 - Math.max(0, 35 - elev) * .24, fwd = (a.reach || 0) + Math.max(0, aim.z) * 7 - Math.max(0, -aim.z) * 8;
      R[`clavicle.${s}`] = R.chest.clone().multiply(mulq(ry(-fwd * k), rz(up * k)));
      const S = this._fk(`upperarm.${s}`, `clavicle.${s}`);
      let u, f, h;
      if (a.ik) {
        const t = this._two(S, a.ik, B.upper, B.fore, a.pole); miss = Math.max(miss, t.miss);
        u = t.mid.clone().sub(S).normalize(); f = t.end.clone().sub(t.mid).normalize(); h = t.h;
      } else {
        u = a.dir.clone().normalize(); const pole = a.pole.clone(); if (!a.world) { u.applyQuaternion(R.chest); pole.applyQuaternion(R.chest); }
        const o = pole.addScaledVector(u, -pole.dot(u)).normalize(); h = new V3().crossVectors(o, u).normalize();
        f = u.clone().applyAxisAngle(h, (a.elbow || 0) * D2R);
      }
      const full = between(u, h, r.u, r.h);
      const swing = new Q().setFromUnitVectors(r.u.clone().applyQuaternion(R[`clavicle.${s}`]), u).multiply(R[`clavicle.${s}`]);
      const tw = twistAngle(swing.clone().invert().multiply(full), r.u);
      R[`upperarm.${s}`] = swing.clone().multiply(new Q().setFromAxisAngle(r.u, tw * .45));
      this._fk(`upperarmTwist.${s}`, `upperarm.${s}`); R[`upperarmTwist.${s}`] = full;
      this._fk(`lowerarm.${s}`, `upperarmTwist.${s}`); const fr = R[`lowerarm.${s}`] = between(f, h, r.f, r.h);
      let hr;
      if (a.fingers || a.palm) {
        const fd = a.fingers ? a.fingers.clone() : f.clone(), pn = a.palm.clone(); if (a.palmSpace) pn.applyQuaternion(R[a.palmSpace]);
        hr = between(fd, new V3().crossVectors(fd, pn), r.hd, new V3().crossVectors(r.hd, r.pn));
      }
      else {                            // hand in line with the forearm; roll is given in degrees
        const straight = new Q().setFromUnitVectors(r.hd, r.f);
        hr = fr.clone().multiply(new Q().setFromAxisAngle(r.f, (a.roll || 0) * k * D2R)).multiply(straight);
        if (a.wrist) hr.multiply(new Q().setFromAxisAngle(new V3().crossVectors(r.pn, r.hd).normalize(), a.wrist * D2R));
      }
      const ht = twistAngle(fr.clone().invert().multiply(hr), r.f);
      this._fk(`lowerarmTwist.${s}`, `lowerarm.${s}`); R[`lowerarmTwist.${s}`] = fr.clone().multiply(new Q().setFromAxisAngle(r.f, ht * .55));
      this._fk(`hand.${s}`, `lowerarmTwist.${s}`); R[`hand.${s}`] = hr;
      const c = a.grip ?? .18, axis = new V3().crossVectors(r.pn, r.hd).normalize();
      for (let n = 1; n <= 5; n++) for (let j = 1; j <= 3; j++) {
        const nm = `finger${n}-${j}.${s}`, par = j === 1 ? `hand.${s}` : `finger${n}-${j - 1}.${s}`; this._fk(nm, par);
        let q;
        if (n === 1) { const ta = J[`finger1-3.${s}`].clone().sub(J[`finger1-1.${s}`]).normalize(); q = new Q().setFromAxisAngle(new V3().crossVectors(r.pn, ta).normalize(), -c * [30, 46, 52][j - 1] * D2R); if (j === 1) q.premultiply(new Q().setFromAxisAngle(r.hd, -c * 62 * k * D2R)); }
        else q = new Q().setFromAxisAngle(axis, -c * [72, 88, 58][j - 1] * D2R);
        R[nm] = R[par].clone().multiply(q);
      }
      // legs: the ball of the foot is placed on the floor, the ankle follows from the heel lift
      const l = p.leg[s], H = this._fk(`upperleg.${s}`, 'hips');
      const yaw = ry(k * ((l.out ?? 8) - r.toeYaw)), foot = l.rot ? l.rot.clone() : mulq(yaw, rx(l.lift || 0), rz(l.tilt || 0));
      const ankle = l.ankle ? l.ankle.clone() : l.ball.clone().add(J[`foot.${s}`].clone().sub(J[`toes.${s}`]).applyQuaternion(foot));
      const pole = l.pole ? l.pole.clone() : Z.clone().applyQuaternion(ry(k * (l.out ?? 8)));
      const t = this._two(H, ankle, B.thigh, B.shin, pole); miss = Math.max(miss, t.miss);
      R[`upperleg.${s}`] = between(t.mid.clone().sub(H), t.h, r.lu, r.lh); this._fk(`lowerleg.${s}`, `upperleg.${s}`);
      R[`lowerleg.${s}`] = between(t.end.clone().sub(t.mid), t.h, r.lf, r.lh); this._fk(`foot.${s}`, `lowerleg.${s}`);
      R[`foot.${s}`] = foot; this._fk(`toes.${s}`, `foot.${s}`); R[`toes.${s}`] = foot.clone().multiply(rx(-(l.toe ?? Math.max(0, l.lift || 0))));
    }
    this.defs.forEach((b, i) => {
      const q = R[b.name], o = this.bones[i];
      if (b.parent < 0) { o.position.copy(P.hips); o.quaternion.copy(q); } else o.quaternion.copy(R[this.defs[b.parent].name]).invert().multiply(q);
    });
    this.miss = miss; return miss;
  }
}
