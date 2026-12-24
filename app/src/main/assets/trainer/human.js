// The FitX human: one body that changes with the user's real height, weight and shape, dressed and rigged.
import * as THREE from './three.module.min.js';
import { Rig } from './rig.js';
const V3 = THREE.Vector3, clamp = THREE.MathUtils.clamp, lerp = THREE.MathUtils.lerp;
const TYPES = { float32: Float32Array, uint16: Uint16Array, int16: Int16Array, uint8: Uint8Array };

export async function loadHumanData(url = '') {
  const [h, b] = await Promise.all([fetch(url + 'human.json').then(r => r.json()), fetch(url + 'human.bin').then(r => r.arrayBuffer())]);
  const a = d => new TYPES[d.t](b, d.o, d.n);
  const D = { n: h.vertices, base: a(h.base), si: a(h.skinIndex), sw: a(h.skinWeight), bones: h.bones, jn: h.joints.names, jp: a(h.joints.pos), ao: a(h.ao), muscle: a(h.muscle), muscles: h.muscles, parts: {}, targets: {} };
  for (const k in h.parts) { const p = h.parts[k]; D.parts[k] = { map: a(p.map), uv: a(p.uv), index: a(p.index) }; }
  for (const t of h.targets) D.targets[t.name] = { s: t.scale, idx: a(t.idx), d: a(t.d), j: a(t.j) };
  return D;
}

export const DEFAULT_LOOK = {
  sex: 'male', heightCm: 172, weightKg: 70, muscle: .45, age: 25, sliders: {}, head: 'oval', face: .5,
  skin: '#b98056', hair: 'textured', hairColor: '#17110d', beard: 'none', eye: '#4a2f1c',
  top: 'tshirt', topColor: '#141a26', bottom: 'shorts', bottomColor: '#0d1119', trim: '#b4f656', shoe: '#e9edf2', shoeSole: '#b4f656'
};

// ------------------------------------------------------------------ shader pieces (rest-pose coordinates, decimetres)
const GLSL_FIELDS = /* glsl */`
float hash31(vec3 p){ p=fract(p*vec3(.1031,.1030,.0973)); p+=dot(p,p.yxz+33.33); return fract((p.x+p.y)*p.z); }
float noise3(vec3 p){ vec3 i=floor(p),f=fract(p); f=f*f*(3.-2.*f);
  return mix(mix(mix(hash31(i),hash31(i+vec3(1,0,0)),f.x),mix(hash31(i+vec3(0,1,0)),hash31(i+vec3(1,1,0)),f.x),f.y),
             mix(mix(hash31(i+vec3(0,0,1)),hash31(i+vec3(1,0,1)),f.x),mix(hash31(i+vec3(0,1,1)),hash31(i+vec3(1,1,1)),f.x),f.y),f.z); }
// inside distance (dm) of the shirt; negative means no cloth
float topField(vec3 p,float armT,vec4 c){                         // c: sleeve length, hem height, neck drop, sleeveless
  float a=abs(p.x);
  float neck=(6.08-c.z*smoothstep(.95,.1,a)*step(0.,p.z)-.33*p.z)-p.y;
  float hem=p.y-c.y, d=min(neck,hem);
  if(c.w>.5){ float hole=(p.y>4.2?mix(1.86,1.34,smoothstep(4.2,5.9,p.y)):mix(2.6,1.86,smoothstep(3.3,4.2,p.y)))-a; d=min(d,hole); }
  else d=min(d,(c.x-armT)*2.5);
  return d; }
float bottomField(vec3 p,vec2 c){ return min(c.x-p.y,p.y-c.y); }   // c: waist height, hem height
`;
const SKIN_PARS = /* glsl */`
uniform vec3 uTone,uBrow,uHl,uHair; uniform float uTime,uHlOn,uStubble,uScalp; uniform vec4 uTop; uniform vec2 uBottom; uniform float uHasTop,uSock;
varying vec3 vR; varying float vArm,vAo,vHlt;
` + GLSL_FIELDS + `
float scalpDeg(vec3 p){ vec3 d=p-vec3(0.,7.42,.30); float ph=degrees(atan(abs(d.x),d.z)),th=degrees(atan(d.y,length(d.xz)));
  float h= ph<25.?mix(34.,33.,ph/25.): ph<42.?mix(33.,30.,(ph-25.)/17.): ph<54.?mix(30.,18.,(ph-42.)/12.): ph<64.?mix(18.,2.,(ph-54.)/10.): ph<73.?mix(2.,-9.,(ph-64.)/9.):
    ph<79.?mix(-9.,5.,(ph-73.)/6.): ph<90.?mix(5.,14.,(ph-79.)/11.): ph<102.?mix(14.,8.,(ph-90.)/12.): ph<114.?mix(8.,-14.,(ph-102.)/12.): ph<130.?mix(-14.,-28.,(ph-114.)/16.):-30.;
  return th-h; }
float beardDeg(vec3 p){ vec3 d=p-vec3(0.,7.42,.30); float ph=degrees(atan(abs(d.x),d.z)),th=degrees(atan(d.y,length(d.xz)));
  float u= ph<12.?-26.: ph<22.?mix(-26.,-30.,(ph-12.)/10.): ph<36.?mix(-30.,-28.,(ph-22.)/14.): ph<50.?mix(-28.,-19.,(ph-36.)/14.): ph<62.?mix(-19.,-12.,(ph-50.)/12.): ph<76.?mix(-12.,-3.,(ph-62.)/14.):-3.-(ph-76.)*6.;
  float l= ph<30.?mix(-58.,-55.,ph/30.): ph<60.?mix(-55.,-47.,(ph-30.)/30.):mix(-47.,-38.,(ph-60.)/20.);
  float lip=(length(vec2(p.x/.33,(p.y-6.615)/.165))-1.)*16.; if(p.z<1.2) lip=20.;
  return min(min(u-th,th-l),lip); }
`;

function patch(mat, uniforms, { vert = '', vmain = '', frag = '', color = '', emissive = '', rough = '', normal = '' }) {
  mat.onBeforeCompile = s => {
    Object.assign(s.uniforms, uniforms);
    s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\n' + vert).replace('#include <begin_vertex>', '#include <begin_vertex>\n' + vmain);
    s.fragmentShader = s.fragmentShader.replace('#include <common>', '#include <common>\n' + frag).replace('#include <color_fragment>', '#include <color_fragment>\n' + color)
      .replace('#include <roughnessmap_fragment>', '#include <roughnessmap_fragment>\n' + rough).replace('#include <normal_fragment_maps>', '#include <normal_fragment_maps>\n' + normal)
      .replace('#include <emissivemap_fragment>', '#include <emissivemap_fragment>\n' + emissive);
  };
  // the same drawing program is used for every person on the stage, so a second body appears without a pause
  const key = 'fitx' + [vert, vmain, frag, color, emissive, rough, normal].join('|').split('').reduce((h, x) => (h * 31 + x.charCodeAt(0)) | 0, 7); mat.customProgramCacheKey = () => key;
  return mat;
}
const VERT = `attribute vec3 rpos; attribute vec4 extra; varying vec3 vR; varying float vArm,vAo,vHlt;`;
const VMAIN = `vR=rpos; vArm=extra.x; vAo=extra.y; vHlt=extra.z;`;

export class Human {
  constructor(data) {
    this.D = data; this.group = new THREE.Group(); this.rig = new Rig(data.bones);
    this.pos = new Float32Array(data.n * 3); this.nrm = new Float32Array(data.n * 3); this.group.add(this.rig.root);
    this.time = { value: 0 }; this.meshes = {}; this.look = { ...DEFAULT_LOOK };
    this._static(); this._materials(); this._meshes();
  }
  _static() {
    const D = this.D, J = n => { const i = D.jn.indexOf(n) * 3; return new V3(D.jp[i], D.jp[i + 1], D.jp[i + 2]); };
    const armBones = ['upperarm', 'upperarmTwist', 'lowerarm', 'lowerarmTwist', 'hand'].flatMap(b => ['L', 'R'].map(s => D.bones.findIndex(x => x.name === `${b}.${s}`)));
    const fingers = D.bones.map((b, i) => b.name.startsWith('finger') ? i : -1).filter(i => i >= 0);
    this.armT = new Float32Array(D.n); const isArm = new Set([...armBones, ...fingers]), p = new V3();
    const seg = { L: [J('upperarm.L'), J('lowerarm.L'), J('hand.L')], R: [J('upperarm.R'), J('lowerarm.R'), J('hand.R')] };
    for (let i = 0; i < D.n; i++) {
      let w = 0; for (let k = 0; k < 4; k++) if (isArm.has(D.si[i * 4 + k])) w += D.sw[i * 4 + k] / 255;
      if (w < .02) { this.armT[i] = -.4; continue; }
      p.fromArray(D.base, i * 3); const [S, E, W] = seg[p.x > 0 ? 'L' : 'R'], u = E.clone().sub(S), f = W.clone().sub(E);
      const t1 = p.clone().sub(S).dot(u) / u.lengthSq(), t2 = p.clone().sub(E).dot(f) / f.lengthSq();
      this.armT[i] = t2 > 0 && t1 > .8 ? 1 + t2 : Math.min(t1, 1);
    }
    // neighbours, for smoothing highlights
    this.hl = new Float32Array(D.n);
    const nb = this.nb = Array.from({ length: D.n }, () => new Set());
    for (const k of ['body', 'tights']) { const { map, index } = D.parts[k]; for (let i = 0; i < index.length; i += 3) { const a = map[index[i]], b = map[index[i + 1]], c = map[index[i + 2]]; nb[a].add(b).add(c); nb[b].add(a).add(c); nb[c].add(a).add(b); } }
    this.bodyIds = new Set(D.parts.body.map);
  }
  _materials() {
    const c = h => new THREE.Color(h), t = this.time;
    const U = this.U = {
      uTone: { value: c('#b98056') }, uBrow: { value: c('#17110d') }, uHair: { value: c('#17110d') }, uHl: { value: c('#35f2ff') }, uHlOn: { value: 0 }, uTime: t,
      uStubble: { value: 0 }, uScalp: { value: 1 }, uTop: { value: new THREE.Vector4(.55, .75, .28, 0) }, uBottom: { value: new THREE.Vector2(1.9, -1.9) }, uHasTop: { value: 1 }, uSock: { value: -6.75 },
      uTopCol: { value: c('#141a26') }, uBotCol: { value: c('#0d1119') }, uTrim: { value: c('#b4f656') }, uIris: { value: c('#4a2f1c') }, uEyeC: { value: new V3() }
    };
    const glow = `totalEmissiveRadiance += uHl*vHlt*uHlOn*(.42+.16*sin(uTime*4.));`;
    this.mSkin = patch(new THREE.MeshPhysicalMaterial({ roughness: .52, sheen: .35, sheenRoughness: .6, sheenColor: c('#ff9a7a'), specularIntensity: .42 }), U, {
      vert: VERT, vmain: VMAIN, frag: SKIN_PARS,
      color: /* glsl */`
        if(uHasTop>.5 && topField(vR,vArm,uTop)>.16) discard;
        if(bottomField(vR,uBottom)>.16 && vArm<.6) discard;
        if(vR.y<uSock-.12) discard;
        float ax=abs(vR.x), face=smoothstep(6.0,6.35,vR.y)*smoothstep(.55,1.0,vR.z);
        vec3 tone=uTone; float n=noise3(vR*3.1)*.5+noise3(vR*9.)*.3+noise3(vR*26.)*.2; tone*=.955+.09*n;
        float warm=face*(exp(-dot(vec2(ax-.52,vR.y-6.95),vec2(ax-.52,vR.y-6.95))/.045)*.55+exp(-dot(vec2(vR.x,vR.y-6.95),vec2(vR.x,vR.y-6.95))/.018)*.4);
        warm+=smoothstep(.76,.9,ax)*step(6.8,vR.y)*step(vR.y,7.7)*.5+smoothstep(1.78,2.0,vArm)*.18+smoothstep(2.15,2.6,vArm)*.22;
        tone=mix(tone,tone*vec3(1.13,.80,.74),clamp(warm,0.,1.));
        float lipd=length(vec2(vR.x/.265,(vR.y-6.622)/.105)); float lip=(1.-smoothstep(.72,1.05,lipd))*step(1.25,vR.z);
        tone=mix(tone,tone*vec3(.92,.60,.58),lip*.75);
        float line=exp(-pow((vR.y-6.625-.012*cos(vR.x*12.))/.011,2.))*step(ax,.235)*step(1.25,vR.z); tone*=1.-.55*line;
        float by=7.50-1.7*pow(max(ax-.36,0.),2.)-.7*pow(max(.36-ax,0.),2.); float bw=mix(.046,.018,smoothstep(.2,.62,ax));
        float bd=abs(vR.y-by)/bw; float bm=(1.-smoothstep(.55,1.15,bd+.45*(noise3(vec3(vR.x*34.-vR.y*20.,vR.y*46.,1.))-.5)))*smoothstep(.115,.17,ax)*(1.-smoothstep(.57,.65,ax))*step(1.0,vR.z);
        tone=mix(tone,uBrow*.9,bm*.86);
        float sc=smoothstep(-3.,5.,scalpDeg(vR)+4.*(noise3(vR*14.)-.5)); tone=mix(tone,mix(tone*.55,uHair,.6),sc*uScalp*step(6.4,vR.y));
        float bf=smoothstep(-1.,7.,beardDeg(vR)+4.*(noise3(vR*18.)-.5))*step(5.7,vR.y); tone=mix(tone,mix(tone*.6,uHair,.55),bf*uStubble*(.6+.4*noise3(vR*60.)));
        diffuseColor.rgb=tone*mix(vec3(.50,.32,.28),vec3(1.),smoothstep(.0,.95,vAo));`,
      rough: `roughnessFactor=mix(roughnessFactor,.34,(1.-smoothstep(.72,1.05,length(vec2(vR.x/.265,(vR.y-6.622)/.105))))*step(1.25,vR.z)); roughnessFactor-=.10*smoothstep(6.0,6.35,vR.y)*smoothstep(.55,1.0,vR.z)*smoothstep(.35,.0,abs(vR.x));`,
      emissive: `float fr=pow(1.-clamp(dot(normalize(vViewPosition),normal),0.,1.),3.); totalEmissiveRadiance+=uTone*vec3(.22,.05,.03)*fr*.5;` + glow
    });
    const cloth = (kind) => patch(new THREE.MeshPhysicalMaterial({ roughness: .78, sheen: .6, sheenRoughness: .5, sheenColor: c('#8fa3c0'), side: THREE.DoubleSide }), U, {
      vert: VERT + `uniform vec4 uTop; uniform vec2 uBottom; uniform float uLooseT,uLooseB; `,
      vmain: VMAIN + (kind === 'top' ? `float near=mix(.25,1.,smoothstep(.0,.7,min(6.08-.33*rpos.z-rpos.y,(uTop.w>.5&&rpos.y>3.4)?1.7-abs(rpos.x):9.))); transformed+=objectNormal*near*(.0060+uLooseT*(.0015+.007*smoothstep(3.6,1.0,rpos.y)*step(extra.x,.05)+.010*smoothstep(.0,.6,extra.x)));`
        : kind === 'bottom' ? `transformed+=objectNormal*(.0045+uLooseB*(.004+.022*smoothstep(.2,-2.,rpos.y)));` : `transformed+=objectNormal*.0035;`),
      frag: SKIN_PARS + `uniform vec3 uTopCol,uBotCol,uTrim;`,
      color: (kind === 'top' ? `float f=topField(vR,vArm,uTop); if(uHasTop<.5||f<0.) discard; vec3 col=uTopCol; float band=1.-smoothstep(.10,.12,f);`
        : kind === 'bottom' ? `float f=bottomField(vR,uBottom); if(f<0.||vArm>.6) discard; vec3 col=uBotCol; float band=max(1.-smoothstep(.09,.11,vR.y-uBottom.y),1.-smoothstep(.30,.32,uBottom.x-vR.y)*1.);
          float lx=vR.y>-3.14?mix(1.51,1.08,(vR.y+3.14)/4.14):mix(1.98,1.51,(vR.y+7.47)/4.33); float an=abs(atan(vR.z-.05,max(abs(vR.x)-lx,.001))); band=max(band,(1.-smoothstep(.15,.17,an))*step(lx,abs(vR.x))*step(vR.y,uBottom.x-.3));`
          : `if(vR.y>uSock||vR.y<-7.55) discard; vec3 col=vec3(.86); float band=step(uSock-.12,vR.y)*.0;`) +
        `float wv=noise3(vR*vec3(44.,60.,44.)); col=mix(col,uTrim,band); col*=.93+.12*wv; if(!gl_FrontFacing) col*=.35; diffuseColor.rgb=col*mix(${kind === 'bottom' ? '.72' : '.5'},1.,smoothstep(.0,.9,vAo));`,
      emissive: glow
    });
    U.uLooseT = { value: 1 }; U.uLooseB = { value: 1 };
    this.mTop = cloth('top'); this.mBottom = cloth('bottom'); this.mSock = cloth('sock');
    this.mEye = patch(new THREE.MeshPhysicalMaterial({ roughness: .18, clearcoat: 1, clearcoatRoughness: .06 }), U, {
      vert: VERT, vmain: VMAIN, frag: SKIN_PARS + 'uniform vec3 uIris;',
      color: `vec3 e=normalize(vR-vec3(sign(vR.x)*.312,7.285,1.245)); float r=length(e.xy-vec2(sign(vR.x)*.02,.0)); vec3 w=vec3(.86,.83,.80)*(1.-.35*smoothstep(.55,1.,r)); w=mix(w,w*vec3(1.,.82,.78),smoothstep(.55,.95,r)*.6);
        float a=atan(e.y,e.x); vec3 iris=uIris*(.75+.65*noise3(vec3(a*7.,r*9.,2.))); iris=mix(iris,iris*.25,smoothstep(.40,.47,r)); vec3 col2=mix(iris,w,smoothstep(.455,.49,r)); col2=mix(vec3(.004),col2,smoothstep(.185,.21,r)); col2*=mix(.55,1.,smoothstep(.75,.15,e.y)); diffuseColor.rgb=col2; if(e.z<-.2) discard;`
    });
    this.mLash = new THREE.MeshStandardMaterial({ color: 0x0a0706, roughness: .9, side: THREE.DoubleSide });
    this.mShoe = new THREE.MeshPhysicalMaterial({ color: 0xe9edf2, roughness: .55, vertexColors: true, clearcoat: .2, clearcoatRoughness: .5 });
    this.mHair = patch(new THREE.MeshPhysicalMaterial({ roughness: .5, sheen: .5, sheenRoughness: .35, sheenColor: c('#6d5a4a'), side: THREE.DoubleSide }), U, {
      vert: VERT + 'attribute float layer; varying float vL;', vmain: VMAIN + 'vL=layer;', frag: SKIN_PARS + 'uniform float uKind,uDens; varying float vL;',
      color: `float fld=uKind<.5?scalpDeg(vR):beardDeg(vR); float ragged=(uKind<.5?5.:2.)*(noise3(vR*34.)-.5); float edge=smoothstep(-1.,6.,fld+ragged-vL*5.);
        vec3 g=vR*uDens; vec3 ci=floor(g); float hh=hash31(ci); vec3 cf=fract(g)-.5; float th=.80*(1.-vL*.55); float clump=noise3(vR*4.5);
        if(edge<.35||(vL>.02&&(length(cf.xy+cf.z*.5)>th||hh*.55+clump*.8<vL*.80))) discard;
        diffuseColor.rgb=uHair*(.45+.85*vL)*(.75+.5*hh);`
    });
    this.mStrand = new THREE.MeshPhysicalMaterial({ color: 0x17110d, roughness: .42, sheen: .7, sheenRoughness: .3, sheenColor: c('#7a6350'), side: THREE.DoubleSide });
  }
  _geo(part, extraVerts) {
    const { map, index } = this.D.parts[part], g = new THREE.BufferGeometry(), n = map.length, D = this.D;
    const si = new Uint8Array(n * 4), sw = new Uint8Array(n * 4), rp = new Float32Array(n * 3), ex = new Float32Array(n * 4);
    for (let i = 0; i < n; i++) { const m = map[i]; for (let k = 0; k < 4; k++) { si[i * 4 + k] = D.si[m * 4 + k]; sw[i * 4 + k] = D.sw[m * 4 + k]; } for (let k = 0; k < 3; k++) rp[i * 3 + k] = D.base[m * 3 + k]; ex[i * 4] = this.armT[m]; ex[i * 4 + 1] = D.ao[m] / 255; }
    g.setAttribute('position', new THREE.BufferAttribute(new Float32Array(n * 3), 3)); g.setAttribute('normal', new THREE.BufferAttribute(new Float32Array(n * 3), 3));
    g.setAttribute('skinIndex', new THREE.BufferAttribute(si, 4)); g.setAttribute('skinWeight', new THREE.BufferAttribute(sw, 4, true));
    g.setAttribute('rpos', new THREE.BufferAttribute(rp, 3)); g.setAttribute('extra', new THREE.BufferAttribute(ex, 4)); g.setIndex(new THREE.BufferAttribute(index.slice(), 1)); g.userData.map = map;
    return g;
  }
  _add(name, geo, mat) { const m = new THREE.SkinnedMesh(geo, mat); m.bind(this.rig.skeleton, new THREE.Matrix4()); m.frustumCulled = false; m.castShadow = true; m.receiveShadow = true; m.name = name; this.group.add(m); this.meshes[name] = m; return m; }
  _meshes() {
    this._add('body', this._geo('body'), this.mSkin);
    const t = this._geo('tights'); this._add('top', t, this.mTop); this._add('bottom', t, this.mBottom); this._add('sock', t, this.mSock);
    this._add('eyes', this._geo('eyes'), this.mEye); this._add('lashes', this._geo('lashes'), this.mLash);
  }
  // ---------------------------------------------------------------- shape
  _morph(list) {
    const D = this.D, p = this.pos, j = this._j = Float32Array.from(D.jp); p.set(D.base);
    for (const [name, k] of list) { const t = D.targets[name]; if (!t || !k) continue; const s = t.s * k, { idx, d } = t; for (let a = 0, b = 0; a < idx.length; a++, b += 3) { const o = idx[a] * 3; p[o] += d[b] * s; p[o + 1] += d[b + 1] * s; p[o + 2] += d[b + 2] * s; } for (let a = 0; a < j.length; a++) j[a] += t.j[a] * k; }
  }
  _macro(L, mu, we) {
    const out = [], pw = x => ({ min: Math.max(0, 1 - 2 * x), average: 1 - Math.abs(2 * x - 1), max: Math.max(0, 2 * x - 1) }), M = pw(mu), W = pw(we), g = L.sex === 'female' ? 'female' : 'male';
    for (const a in M) for (const b in W) out.push([`${g}-${a}muscle-${b}weight`, M[a] * W[b]]);
    const f = clamp(L.face ?? .5, 0, 1); out.push([`${g}-face-asian`, .30 * (1 - f) + .1], [`${g}-face-caucasian`, .55], [`${g}-face-african`, .05 + .30 * f]);
    out.push([`${g}-old`, clamp((L.age - 32) / 45, 0, .75)]);
    if (L.head) out.push(['head-' + L.head, .55]);
    for (const k in L.sliders || {}) { const x = L.sliders[k]; if (x) out.push([k + (x > 0 ? '+' : '-'), Math.abs(x) * .8]); }
    return out;
  }
  _measure() {
    const { map, index } = this.D.parts.body, p = this.pos; let lo = 1e9, hi = -1e9, vol = 0;
    for (let i = 0; i < map.length; i++) { const y = p[map[i] * 3 + 1]; if (y < lo) lo = y; if (y > hi) hi = y; }
    for (let i = 0; i < index.length; i += 3) { const a = map[index[i]] * 3, b = map[index[i + 1]] * 3, c = map[index[i + 2]] * 3; vol += p[a] * (p[b + 1] * p[c + 2] - p[b + 2] * p[c + 1]) + p[a + 1] * (p[b + 2] * p[c] - p[b] * p[c + 2]) + p[a + 2] * (p[b] * p[c + 1] - p[b + 1] * p[c]); }
    return { lo, hi, vol: Math.abs(vol / 6) };
  }
  /** Finds the body whose real volume matches the user's height and weight. */
  fit(L) {
    const H = L.heightCm / 100, bmi = clamp(L.weightKg / (H * H), 17, 42), want = bmi * H * H;
    const mass = (mu, we) => { this._morph(this._macro(L, mu, we)); const m = this._measure(), s = H * 10 / (m.hi - m.lo); return m.vol * s * s * s * .985; };
    let mu = clamp(L.muscle, .05, .95);
    for (let step = 0; step < 24; step++) {                         // widen the muscle range only if the weight cannot be reached
      const a = mass(mu, 0), b = mass(mu, 1);
      if (want > b && mu > .02 && mu < .98) { mu = mu > .55 ? Math.min(.98, mu + .08) : Math.max(.02, mu - .08); continue; }
      if (want < a && mu > .02) { mu = Math.max(.02, mu - .08); continue; }
      break;
    }
    let lo = 0, hi = 1; for (let i = 0; i < 9; i++) { const m = (lo + hi) / 2; if (mass(mu, m) < want) lo = m; else hi = m; }
    return { muscle: mu, weight: (lo + hi) / 2 };
  }
  setLook(look) {
    const L = this.look = { ...this.look, ...look }, D = this.D, U = this.U; const f = this.fitted = this.fit(L); this._morph(this._macro(L, f.muscle, f.weight));
    const m = this._measure(), s = L.heightCm / 100 / (m.hi - m.lo), sole = this.sole = L.barefoot ? 0 : .024, p = this.pos, off = -m.lo * s + sole;
    for (let i = 0; i < p.length; i += 3) { p[i] *= s; p[i + 1] = p[i + 1] * s + off; p[i + 2] *= s; }
    this.scale = s; const J = {}; D.jn.forEach((n, i) => J[n] = new V3(this._j[i * 3] * s, this._j[i * 3 + 1] * s + off, this._j[i * 3 + 2] * s));
    this.rig.setRest(J); this._normals();
    for (const k of ['body', 'top', 'eyes', 'lashes']) this._fill(this.meshes[k].geometry);
    const set = (u, h) => U[u].value.set(h); set('uTone', L.skin); set('uHair', L.hairColor); set('uBrow', L.hairColor); set('uTopCol', L.topColor); set('uBotCol', L.bottomColor); set('uTrim', L.trim); set('uIris', L.eye);
    const T = { tshirt: [.62, .55, .12, 0], tank: [.2, .55, .62, 1], long: [1.93, .55, .1, 0], crop: [.2, 3.35, .5, 1] }[L.top] || [.62, .55, .12, 0];
    U.uTop.value.set(...T); U.uLooseT.value = L.top === 'tshirt' ? 1 : .12; U.uBottom.value.set(1.95, L.bottom === 'leggings' ? -6.9 : L.bottom === 'short' ? -.9 : -2.0); U.uLooseB.value = L.bottom === 'shorts' ? 1 : .1;
    U.uScalp.value = L.hair === 'bald' ? .12 : 1; U.uStubble.value = { none: 0, stubble: .75, short: .9, full: .95 }[L.beard] ?? 0;
    this.mStrand.color.set(L.hairColor); this._shoes(); this._hair(); return this;
  }
  _normals() {
    const p = this.pos, n = this.nrm; n.fill(0);
    for (const k of ['body', 'tights', 'eyes', 'lashes']) { const { map, index } = this.D.parts[k]; for (let i = 0; i < index.length; i += 3) {
      const a = map[index[i]] * 3, b = map[index[i + 1]] * 3, c = map[index[i + 2]] * 3, ux = p[b] - p[a], uy = p[b + 1] - p[a + 1], uz = p[b + 2] - p[a + 2], vx = p[c] - p[a], vy = p[c + 1] - p[a + 1], vz = p[c + 2] - p[a + 2];
      const x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx; for (const o of [a, b, c]) { n[o] += x; n[o + 1] += y; n[o + 2] += z; } } }
    for (let i = 0; i < n.length; i += 3) { const l = Math.hypot(n[i], n[i + 1], n[i + 2]) || 1; n[i] /= l; n[i + 1] /= l; n[i + 2] /= l; }
  }
  _fill(g) {
    const map = g.userData.map, P = g.attributes.position.array, N = g.attributes.normal.array;
    for (let i = 0; i < map.length; i++) for (let k = 0; k < 3; k++) { P[i * 3 + k] = this.pos[map[i] * 3 + k]; N[i * 3 + k] = this.nrm[map[i] * 3 + k]; }
    g.attributes.position.needsUpdate = g.attributes.normal.needsUpdate = true;
  }
  // ---------------------------------------------------------------- shoes, shaped around the real foot
  _shoes() {
    if (this.meshes.shoes) { this.group.remove(this.meshes.shoes); this.meshes.shoes.geometry.dispose(); }
    const D = this.D, J = this.rig.J, P = [], C = [], SI = [], SW = [], I = [], base = new THREE.Color(this.look.shoe), sole = new THREE.Color(this.look.shoeSole), dark = new THREE.Color('#12161f');
    const bi = n => D.bones.findIndex(b => b.name === n);
    for (const side of ['L', 'R']) {
      const k = side === 'L' ? 1 : -1, A = J[`foot.${side}`], T = J[`toes.${side}`], pts = []; const dir = new V3(T.x - A.x, 0, T.z - A.z).normalize(), lat = new V3(dir.z * k, 0, -dir.x * k);
      for (const i of D.parts.tights.map) if (D.base[i * 3 + 1] < -7.0 && D.base[i * 3] * k > 0) { const q = new V3().fromArray(this.pos, i * 3).sub(A); pts.push([q.dot(dir), q.y + A.y, q.dot(lat)]); }
      const z0 = Math.min(...pts.map(q => q[0])), z1 = Math.max(...pts.map(q => q[0])), L = z1 - z0, RINGS = 26, SEG = 22, hs = this.sole;
      const prof = []; for (let r = 0; r <= RINGS; r++) {
        const z = z0 + L * clamp((r / RINGS) * 1.09 - .045, 0, 1), near = pts.filter(q => Math.abs(q[0] - z) < L * .075 && q[1] < A.y + .012); const use = near.length ? near : pts;
        prof.push({ lo: Math.min(...use.map(q => q[2])), hi: Math.max(...use.map(q => q[2])), top: Math.max(...use.map(q => q[1])) });
      }
      for (let it = 0; it < 3; it++) for (let r = 1; r < RINGS; r++) for (const f of ['lo', 'hi', 'top']) prof[r][f] = (prof[r - 1][f] + 2 * prof[r][f] + prof[r + 1][f]) / 4;
      const start = P.length / 3, fi = bi(`foot.${side}`), ti = bi(`toes.${side}`), toeAt = T.clone().sub(A).dot(dir), g = .008;
      const push = (z, y, x, col) => { const w = new V3().copy(A).addScaledVector(dir, z).addScaledVector(lat, x); P.push(w.x, y, w.z); C.push(col.r, col.g, col.b); const t = clamp((z - toeAt + .012) / .035, 0, 1) * .95; SI.push(fi, ti, 0, 0); SW.push(1 - t, t, 0, 0); };
      for (let r = -2; r <= RINGS + 2; r++) {
        const q = prof[clamp(r, 0, RINGS)], end = r < 0 ? -r / 2 : r > RINGS ? (r - RINGS) / 2 : 0, z = z0 - .009 + (L + .021) * clamp(r, 0, RINGS) / RINGS + (r < 0 ? -1 : r > RINGS ? 1 : 0) * [0, .004, .005][Math.abs(end * 2) | 0];
        const u = clamp(r / RINGS, 0, 1), round = Math.pow(1 - Math.pow(Math.abs(u * 2 - 1), u > .5 ? 2.9 : 4.2), .5) * (end ? (1 - end * .7) : 1), mid = (q.lo + q.hi) / 2, hw = ((q.hi - q.lo) / 2 + g) * Math.max(round, end ? .10 : .34), spring = .010 * Math.pow(Math.max(0, u - .72) / .28, 2) + .004 * Math.pow(Math.max(0, .12 - u) / .12, 2);
        const topY = lerp(hs + .012, Math.max(q.top + g * .9, hs + .035), Math.pow(clamp(round * 1.15, 0, 1), .8)), wedge = hs + .010 * (1 - u);
        for (let a = 0; a <= SEG; a++) {                             // sole edge, side wall, over the top, and back
          const t = a / SEG * Math.PI, c = Math.cos(t), sn = Math.sin(t); const y = wedge + (topY - wedge) * Math.pow(sn, .62), x = mid - c * hw * (1 + .04 * (1 - sn));
          push(z, y + spring, x, (sn < .30 || u > .90) ? base.clone().lerp(dark, .10) : base);
        }
        for (const [yy, out, col] of [[wedge + .001, 1.075, sole], [.004, 1.06, sole], [0, .98, dark], [0, 0, dark]]) for (const e of [-1, 1]) push(z, yy + spring * (yy < .01 ? 1 : 1), mid + e * hw * out, col);
      }
      const ring = SEG + 1 + 8, rows = RINGS + 5;
      for (let r = 0; r < rows - 1; r++) {
        for (let a = 0; a < SEG; a++) { const o = start + r * ring + a; I.push(o, o + 1, o + ring, o + 1, o + ring + 1, o + ring); }
        for (let b = 0; b < 3; b++) for (const e of [0, 1]) { const o = start + r * ring + SEG + 1 + b * 2 + e, n = o + 2; if (e) I.push(o, n, o + ring, n, n + ring, o + ring); else I.push(o, o + ring, n, n, o + ring, n + ring); }
      }
      for (const r of [0, rows - 1]) { const o = start + r * ring; for (let a = 1; a < SEG; a++) r ? I.push(o, o + a, o + a + 1) : I.push(o, o + a + 1, o + a); const s = o + SEG + 1; r ? I.push(s, s + 2, s + 1, s + 1, s + 2, s + 3) : I.push(s, s + 1, s + 2, s + 1, s + 3, s + 2); }
      // padded collar around the ankle
      const cs = P.length / 3, col = [], CA = 24; for (let a = 0; a < CA; a++) { const t = a / CA * 2 * Math.PI, dz = Math.cos(t), dx = Math.sin(t); let rad = 0; for (const q of pts) { if (Math.abs(q[1] - (A.y + .004)) > .016) continue; const l = Math.hypot(q[0], q[2]); if (l > .001 && (q[0] * dz + q[2] * dx) / l > .86) rad = Math.max(rad, l * ((q[0] * dz + q[2] * dx) / l)); } col.push(Math.min(rad || .04, .062)); }
      for (let it = 0; it < 2; it++) col.forEach((_, i) => col[i] = (col[(i + CA - 1) % CA] + 2 * col[i] + col[(i + 1) % CA]) / 4);
      for (const [dy, o, c2] of [[-.040, .012, base], [-.012, .0125, base], [.004, .0115, dark], [.0075, .006, dark], [.001, .001, dark]]) for (let a = 0; a < CA; a++) { const t = a / CA * 2 * Math.PI; const lift = .012 * Math.max(0, -Math.cos(t)) + .006 * Math.max(0, Math.cos(t)); push(Math.cos(t) * (col[a] + o), A.y + dy + (dy > -.03 ? lift : 0), Math.sin(t) * (col[a] + o), c2); }
      for (let r = 0; r < 4; r++) for (let a = 0; a < CA; a++) { const o = cs + r * CA + a, n = cs + r * CA + (a + 1) % CA; k > 0 ? I.push(o, n, o + CA, n, n + CA, o + CA) : I.push(o, o + CA, n, n, o + CA, n + CA); }
    }
    const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.Float32BufferAttribute(P, 3)); g.setAttribute('color', new THREE.Float32BufferAttribute(C, 3)); g.setAttribute('skinIndex', new THREE.Uint16BufferAttribute(SI, 4)); g.setAttribute('skinWeight', new THREE.Float32BufferAttribute(SW, 4)); g.setIndex(I); g.computeVertexNormals();
    this.mShoe.side = THREE.DoubleSide; this._add('shoes', g, this.mShoe);
  }
  // ---------------------------------------------------------------- hair: layered strands grown from the scalp
  _deg(p) { const dx = p[0], dy = p[1] - 7.42, dz = p[2] - .3; return [Math.atan2(Math.abs(dx), dz) * 57.2958, Math.atan2(dy, Math.hypot(dx, dz)) * 57.2958]; }
  _shell(name, kind, layers, dens, lengthAt, combAt) {
    const D = this.D, { map, index } = D.parts.body, keep = [], s = this.scale;
    for (let i = 0; i < index.length; i += 3) { let ok = false; for (let k = 0; k < 3; k++) { const b = D.base, m = map[index[i + k]] * 3; const y = b[m + 1]; if (y < 5.9) continue; const [ph, th] = this._deg([b[m], y, b[m + 2]]); if (kind ? (th < 2 && th > -66 && ph < 86 && b[m + 2] > .3) : th > -38) ok = true; } if (ok) keep.push(index[i], index[i + 1], index[i + 2]); }
    const ids = [...new Set(keep)], re = new Map(ids.map((v, i) => [v, i])), n = ids.length, N = n * layers, g = new THREE.BufferGeometry();
    const P = new Float32Array(N * 3), Nn = new Float32Array(N * 3), SI = new Uint8Array(N * 4), SW = new Uint8Array(N * 4), R = new Float32Array(N * 3), E = new Float32Array(N * 4), LY = new Float32Array(N), I = [];
    for (let l = 0; l < layers; l++) { const h = l / (layers - 1);
      ids.forEach((r, i) => { const m = map[r], o = l * n + i, b = [D.base[m * 3], D.base[m * 3 + 1], D.base[m * 3 + 2]], dg = this._deg(b), len = lengthAt(dg, b) * s, cb = combAt(dg, b);
        for (let k = 0; k < 3; k++) { P[o * 3 + k] = this.pos[m * 3 + k] + (this.nrm[m * 3 + k] * h + cb[k] * h * h) * len + this.nrm[m * 3 + k] * .0008; Nn[o * 3 + k] = this.nrm[m * 3 + k]; R[o * 3 + k] = b[k]; }
        for (let k = 0; k < 4; k++) { SI[o * 4 + k] = D.si[m * 4 + k]; SW[o * 4 + k] = D.sw[m * 4 + k]; } LY[o] = h; });
      for (const v of keep) I.push(l * n + re.get(v)); }
    const A = (k, a, z, nm) => g.setAttribute(k, new THREE.BufferAttribute(a, z, nm)); A('position', P, 3); A('normal', Nn, 3); A('skinIndex', SI, 4); A('skinWeight', SW, 4, true); A('rpos', R, 3); A('extra', E, 4); A('layer', LY, 1); g.setIndex(I);
    const mat = this.mHair.clone(), U = { ...this.U, uKind: { value: kind }, uDens: { value: dens } }; const src = this.mHair.onBeforeCompile; mat.onBeforeCompile = sh => { src(sh); sh.uniforms.uKind = U.uKind; sh.uniforms.uDens = U.uDens; }; mat.customProgramCacheKey = this.mHair.customProgramCacheKey;
    return this._add(name, g, mat);
  }
  _hair() {
    for (const k of ['hair', 'beard', 'tail']) if (this.meshes[k]) { this.group.remove(this.meshes[k]); this.meshes[k].geometry.dispose(); delete this.meshes[k]; }
    const st = this.look.hair, ss = (a, b, x) => { const t = clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); };
    const slick = ['ponytail', 'bun'].includes(st);
    if (st !== 'bald') {
      const F = { buzz: () => .05, fade: ([p, t]) => .035 + .20 * ss(26, 56, t), textured: ([p, t], b) => .05 + (.15 + .07 * ss(.0, 1.1, b[2])) * ss(20, 48, t), curly: ([p, t]) => .16 + .26 * ss(8, 45, t), ponytail: () => .06, bun: () => .06, bob: ([p, t]) => .16 + .10 * ss(0, 50, t) }[st] || (() => .12);
      const C = { textured: (d, b) => [.9 * Math.sin(b[0] * 4 + b[2] * 3), -.25, 1.0 + .5 * Math.sin(b[0] * 9)], fade: () => [0, .1, .4], ponytail: (d, b) => [-b[0] * .4, .2, -.9], bun: (d, b) => [-b[0] * .4, .3, -.8], bob: (d, b) => [0, -.9, 0] }[st] || (() => [0, 0, 0]);
      this._shell('hair', 0, slick ? 7 : 18, st === 'curly' ? 9 : slick ? 26 : 18, F, C);
    }
    if (['short', 'full'].includes(this.look.beard)) this._shell('beard', 1, this.look.beard === 'full' ? 12 : 7, 20, ([p, t]) => (this.look.beard === 'full' ? .24 : .07) * (p < 24 && t > -36 ? .3 : 1), () => [0, -.5, .1]);
    if (slick || st === 'bob') this._strands(st);
  }
  _strands(st) {
    const J = this.rig.J, s = this.scale, P = [], N = [], SI = [], SW = [], I = [], head = this.D.bones.findIndex(b => b.name === 'head'); let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
    const top = J.head.clone(), at = (x, y, z) => { const e = this._headAnchor || (this._headAnchor = null); return new V3(top.x + x * s, top.y + y * s, top.z + z * s); };
    const ribbon = (pts, w, nr) => { const b = P.length / 3; pts.forEach((p, i) => { const d = (pts[Math.min(i + 1, pts.length - 1)]).clone().sub(pts[Math.max(i - 1, 0)]).normalize(), sd = new V3().crossVectors(d, nr).normalize(), u = i / (pts.length - 1), ww = w * (1 - .72 * u * u) * (.55 + .45 * Math.min(1, u * 5)); for (const e of [-1, 1]) { const q = p.clone().addScaledVector(sd, e * ww); P.push(q.x, q.y, q.z); const n = nr.clone().addScaledVector(sd, e * .5).normalize(); N.push(n.x, n.y, n.z); SI.push(head, 0, 0, 0); SW.push(1, 0, 0, 0); } if (i) { const o = b + i * 2; I.push(o - 2, o - 1, o, o - 1, o + 1, o); } }); };
    if (st === 'ponytail') { const T = at(0, .72, -1.12); for (let i = 0; i < 90; i++) { const a = rnd() * 6.283, r = Math.sqrt(rnd()), L = (2.3 + rnd() * .9) * s, pts = []; for (let k = 0; k <= 9; k++) { const u = k / 9, bulge = (.10 + .26 * Math.sin(Math.min(1, u * 1.35) * Math.PI) * (1 - .3 * u)) * s; pts.push(new V3(T.x + Math.cos(a) * r * bulge, T.y + .14 * s * Math.sin(u * 2.4) - L * Math.pow(u, 1.45) + Math.sin(a) * r * bulge * .4, T.z - (.55 * s) * Math.sin(Math.min(1, u * 1.7) * 1.57) + Math.sin(a) * r * bulge * .8 + .2 * s * u * u)); } ribbon(pts, .042 * s, new V3(Math.cos(a), .15, Math.sin(a) - .35).normalize()); } }
    if (st === 'bun') { const T = at(0, .98, -1.18); for (let i = 0; i < 70; i++) { const a0 = rnd() * 6.283, tilt = (rnd() - .5) * 2.4, R = (.36 + rnd() * .10) * s, pts = []; for (let k = 0; k <= 8; k++) { const a = a0 + k / 8 * 2.6; const q = new V3(Math.cos(a) * R, Math.sin(a) * R, 0).applyAxisAngle(new V3(1, 0, 0), tilt).applyAxisAngle(new V3(0, 1, 0), tilt * .6); pts.push(q.multiplyScalar(1 - .12 * Math.sin(k / 8 * 3.14)).add(T)); } ribbon(pts, .07 * s, pts[4].clone().sub(T).normalize()); } }
    if (st === 'bob') { const c = at(0, -.10, -.12); for (let i = 0; i < 260; i++) { const f = i / 260, a = (-1 + 2 * f) * 2.36 + Math.PI, el = .30 + rnd() * 1.2, pts = [], rx0 = .99 * s, rz = 1.17 * s, len = (1.55 + rnd() * .25) * s; for (let k = 0; k <= 9; k++) { const u = k / 9, e = el * (1 - Math.min(1, u * 2.1)); const out = 1 + .05 * Math.sin(u * 3) + rnd() * .012, y = u < .475 ? Math.sin(e) * 1.17 * s : -(u - .475) / .525 * len; const rad = Math.cos(Math.max(e, 0)); pts.push(new V3(c.x + Math.sin(a) * rad * rx0 * out * 1.02, c.y + y, c.z + Math.cos(a) * rad * rz * out)); } ribbon(pts, .055 * s, new V3(Math.sin(a), .2, Math.cos(a)).normalize()); } }
    const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.Float32BufferAttribute(P, 3)); g.setAttribute('normal', new THREE.Float32BufferAttribute(N, 3)); g.setAttribute('skinIndex', new THREE.Uint16BufferAttribute(SI, 4)); g.setAttribute('skinWeight', new THREE.Float32BufferAttribute(SW, 4)); g.setIndex(I); this._add('tail', g, this.mStrand);
  }
  // ---------------------------------------------------------------- muscle highlight and picking
  highlight(names, color) {
    const D = this.D, ids = new Set((names || []).map(n => D.muscles.indexOf(n))), h = this.hl; for (let i = 0; i < D.n; i++) h[i] = ids.has(D.muscle[i]) ? 1 : 0;
    if (ids.size) for (let it = 0; it < 2; it++) { const c = h.slice(); for (let i = 0; i < D.n; i++) { const nb = this.nb[i]; if (!nb.size) continue; let s = c[i] * 2; for (const j of nb) s += c[j]; h[i] = s / (nb.size + 2); } }
    for (const k of ['body', 'top']) { const g = this.meshes[k].geometry, e = g.attributes.extra, m = g.userData.map; for (let i = 0; i < m.length; i++) e.array[i * 4 + 2] = h[m[i]]; e.needsUpdate = true; }
    this.U.uHlOn.value = ids.size ? 1 : 0; if (color) this.U.uHl.value.set(color);
  }
  muscleAt(raycaster) {
    this.group.updateMatrixWorld(true); const hit = raycaster.intersectObject(this.meshes.top, false)[0]; if (!hit) return null;
    const g = this.meshes.top.geometry, c = [hit.face.a, hit.face.b, hit.face.c].map(i => this.D.muscle[g.userData.map[i]]).filter(x => x); return c.length ? this.D.muscles[c.sort((a, b) => c.filter(x => x === b).length - c.filter(x => x === a).length)[0]] : null;
  }
  apply(pose) { return this.rig.apply(pose); }
}
