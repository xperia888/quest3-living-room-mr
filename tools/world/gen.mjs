// 程序化生成"远古世界"场景：地面、蕨类、苏铁、树蕨、南洋杉、木贼、岩石、湖、远山、火山
// 输出 prehistoric.glb（原点 = 孩子站的位置，+Z 朝前；单位米）
import { Document, NodeIO } from '/tmp/threechk/node_modules/@gltf-transform/core/dist/index.js';
import { createRequire } from 'module';
const require = createRequire(import.meta.url);
const { PNG } = require('/tmp/threechk/node_modules/pngjs');
const jpeg = require('/tmp/threechk/node_modules/jpeg-js');
const OUT = process.argv[2] || '/tmp/world/prehistoric.glb';

// ---------- 随机数 / 噪声 ----------
let seed = 20261217; const rnd = () => { seed = (seed * 1664525 + 1013904223) >>> 0; return seed / 4294967296; };
const R = (a, b) => a + (b - a) * rnd();
function makeNoise(P) { const g = new Float32Array(P * P).map(() => rnd()); const sm = t => t * t * (3 - 2 * t);
  return (x, y) => { const xi = Math.floor(x), yi = Math.floor(y), fx = sm(x - xi), fy = sm(y - yi); const a = (i, j) => g[(((j % P) + P) % P) * P + (((i % P) + P) % P)];
    return a(xi, yi) * (1 - fx) * (1 - fy) + a(xi + 1, yi) * fx * (1 - fy) + a(xi, yi + 1) * (1 - fx) * fy + a(xi + 1, yi + 1) * fx * fy; }; }
const n1 = makeNoise(64), n2 = makeNoise(64), n3 = makeNoise(64);
// 可平铺噪声：格点下标按 per 取模（per 必须是整数）
function makePer() { const g = new Float32Array(256 * 256).map(() => rnd()); const sm = t => t * t * (3 - 2 * t);
  return (x, y, per) => { const xi = Math.floor(x), yi = Math.floor(y), fx = sm(x - xi), fy = sm(y - yi); const a = (i, j) => g[(((j % per) + per) % per) * 256 + (((i % per) + per) % per)];
    return a(xi, yi) * (1 - fx) * (1 - fy) + a(xi + 1, yi) * fx * (1 - fy) + a(xi, yi + 1) * (1 - fx) * fy + a(xi + 1, yi + 1) * fx * fy; }; }
const p1 = makePer(), p2 = makePer(), p3 = makePer();
const pfbm = (nz, u, v, per, o) => { let s = 0, a = 0.5, f = 1; for (let i = 0; i < o; i++) { s += a * nz(u * f, v * f, per * f); a *= 0.5; f *= 2; } return s; };
const fbm = (nz, x, y, o = 4) => { let s = 0, a = 0.5, f = 1; for (let i = 0; i < o; i++) { s += a * nz(x * f, y * f); a *= 0.5; f *= 2; } return s; };

// ---------- 贴图 ----------
function jpg(w, h, fn) { const d = Buffer.alloc(w * h * 4); for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { const c = fn(x, y); const i = (y * w + x) * 4; d[i] = c[0]; d[i + 1] = c[1]; d[i + 2] = c[2]; d[i + 3] = 255; }
  return new Uint8Array(jpeg.encode({ data: d, width: w, height: h }, 88).data); }
const mix = (a, b, t) => a.map((v, i) => v + (b[i] - v) * t);
const cl = v => Math.max(0, Math.min(255, Math.round(v)));
// 地面：可平铺的泥土 + 苔藓 + 落叶碎屑（周期 512 像素 = 噪声周期 64 的整数倍）
const groundTex = jpg(1024, 1024, (x, y) => {
  const u = x / 1024 * 8, v = y / 1024 * 8;
  const m = pfbm(p1, u, v, 8, 5), g = pfbm(p2, u, v, 8, 4);
  const grain = p3(x / 1024 * 128, y / 1024 * 128, 128), fine = p3(x / 1024 * 256 + 0.5, y / 1024 * 256 + 0.5, 256);
  let c = mix([66, 52, 36], [52, 74, 32], Math.max(0, Math.min(1, (m - 0.40) * 3.5)));   // 深色泥土 → 苔藓
  c = mix(c, [70, 96, 40], Math.max(0, Math.min(1, (m - 0.58) * 4)));                    // 低矮的蕨和苔藓
  c = mix(c, [104, 92, 66], Math.max(0, (g - 0.64) * 3));                                 // 裸露的砂土
  c = c.map(v => v * (0.72 + grain * 0.32 + fine * 0.18));
  return c.map(cl);
});
// 植物图集：4×4 色块，每块 64 像素，带一点噪声
const SW = [
  [48, 92, 36], [76, 120, 44], [86, 98, 42], [92, 66, 44],     // 0 深绿蕨 1 浅绿蕨 2 苏铁橄榄 3 树皮棕
  [60, 46, 34], [118, 112, 104], [126, 104, 84], [88, 122, 60], // 4 深树皮 5 灰岩 6 暖岩 7 木贼绿
  [34, 62, 34], [80, 100, 50], [150, 136, 104], [52, 46, 44],    // 8 针叶深绿 9 苔藓 10 砂 11 火山岩
  [150, 150, 148], [110, 80, 52], [64, 108, 52], [176, 160, 120],// 12 烟灰 13 红褐 14 中绿 15 浅砂
];
const atlasTex = jpg(256, 256, (x, y) => { const s = SW[Math.floor(y / 64) * 4 + Math.floor(x / 64)]; const k = 0.82 + n1(x * 0.25, y * 0.25) * 0.3; return s.map(v => cl(v * k)); });
const swUV = (i) => { const cx = (i % 4) * 0.25 + 0.125, cy = Math.floor(i / 4) * 0.25 + 0.125; return [cx + R(-0.09, 0.09), cy + R(-0.09, 0.09)]; };

// ---------- 几何缓冲 ----------
class Geo { constructor() { this.p = []; this.n = []; this.uv = []; this.i = []; }
  v(p, n, uv) { this.p.push(...p); this.n.push(...n); this.uv.push(...uv); return this.p.length / 3 - 1; }
  tri(a, b, c) { this.i.push(a, b, c); } }
const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]], add = (a, b) => [a[0] + b[0], a[1] + b[1], a[2] + b[2]], mul = (a, s) => a.map(v => v * s);
const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
const norm = a => { const l = Math.hypot(...a) || 1; return a.map(v => v / l); };
// 叶片的法线往上偏，双面材质下看起来像被阳光照亮
const leafN = (fn) => norm(add(fn[1] < 0 ? mul(fn, -1) : fn, [0, 1.6, 0]));
const plants = new Geo();
function leafTri(g, a, b, c, sw) { const fn = norm(cross(sub(b, a), sub(c, a))); const n = leafN(fn); const uv = swUV(sw); g.tri(g.v(a, n, uv), g.v(b, n, uv), g.v(c, n, uv)); }
function quadLeaf(g, a, b, c, d, sw) { leafTri(g, a, b, c, sw); leafTri(g, a, c, d, sw); }
// 一片羽状复叶：沿着弯曲的叶轴，两边一对对小叶
function frond(g, base, dir, len, width, droop, sw, pairs = 7) {
  const d = norm([dir[0], 0, dir[2]]); const side = norm(cross([0, 1, 0], d)); const up0 = dir[1];
  let prev = null;
  for (let k = 0; k <= pairs; k++) {
    const t = k / pairs; const along = t * len;
    const y = up0 * along - droop * t * t * len;
    const c = add(base, add(mul(d, along * Math.sqrt(Math.max(0.05, 1 - up0 * up0))), [0, y, 0]));
    if (prev && k < pairs + 1) {
      const w = width * Math.sin(Math.PI * (0.15 + 0.85 * t)) * (1 - t * 0.6);
      for (const s of [-1, 1]) { const tip = add(add(c, mul(side, s * w)), [0, -w * 0.25, 0]); const back = add(prev, mul(side, s * w * 0.25)); leafTri(plants, prev, c, tip, sw); leafTri(plants, prev, tip, back, sw); }
    }
    prev = c;
  }
}
function cylinder(g, base, h, r0, r1, segs, sw, bend = [0, 0]) {
  const rings = 4; const idx = [];
  for (let k = 0; k <= rings; k++) { const t = k / rings; const r = r0 + (r1 - r0) * t; const off = [bend[0] * t * t * h, t * h, bend[1] * t * t * h]; const row = [];
    for (let s = 0; s < segs; s++) { const a = s / segs * Math.PI * 2; const n = [Math.cos(a), 0, Math.sin(a)]; const uv = [((sw % 4) * 0.25 + 0.04 + 0.17 * s / segs), (Math.floor(sw / 4) * 0.25 + 0.04 + 0.17 * t)];
      row.push(g.v(add(base, add(off, [n[0] * r, 0, n[2] * r])), n, uv)); } idx.push(row); }
  for (let k = 0; k < rings; k++) for (let s = 0; s < segs; s++) { const a = idx[k][s], b = idx[k][(s + 1) % segs], c = idx[k + 1][(s + 1) % segs], d = idx[k + 1][s]; g.tri(a, c, b); g.tri(a, d, c); }
  return add(base, [bend[0] * h, h, bend[1] * h]);
}
// 椭球（树冠、岩石、烟团），带噪声变形
function blob(g, c, rx, ry, rz, sw, rough = 0.25, segs = 10, rings = 6, flatBottom = false) {
  const idx = [];
  for (let k = 0; k <= rings; k++) { const phi = k / rings * Math.PI; const row = [];
    for (let s = 0; s < segs; s++) { const th = s / segs * Math.PI * 2; let n = [Math.sin(phi) * Math.cos(th), Math.cos(phi), Math.sin(phi) * Math.sin(th)];
      const j = 1 + (rnd() - 0.5) * rough * 2 * Math.sin(phi); let p = [c[0] + n[0] * rx * j, c[1] + n[1] * ry * j, c[2] + n[2] * rz * j]; if (flatBottom && p[1] < c[1] - ry * 0.3) p[1] = c[1] - ry * 0.3;
      row.push(g.v(p, norm([n[0] / rx, n[1] / ry, n[2] / rz]), swUV(sw))); } idx.push(row); }
  for (let k = 0; k < rings; k++) for (let s = 0; s < segs; s++) { const a = idx[k][s], b = idx[k][(s + 1) % segs], cc = idx[k + 1][(s + 1) % segs], d = idx[k + 1][s]; g.tri(a, b, cc); g.tri(a, cc, d); }
}

// ---------- 植物 ----------
function fern(p, size) { const n = 7 + Math.floor(rnd() * 4); const sw = rnd() < 0.5 ? 0 : (rnd() < 0.5 ? 1 : 14);
  for (let i = 0; i < n; i++) { const a = i / n * Math.PI * 2 + R(-0.3, 0.3); const up = R(0.45, 0.8); frond(plants, add(p, [0, 0.03, 0]), [Math.cos(a), up, Math.sin(a)], size * R(0.8, 1.15), size * 0.22, size * R(0.25, 0.5), sw, 6); } }
function cycad(p, size) { const h = size * R(0.5, 1.1); const top = cylinder(plants, p, h, size * 0.22, size * 0.17, 7, 13);
  const n = 12 + Math.floor(rnd() * 5); for (let i = 0; i < n; i++) { const a = i / n * Math.PI * 2 + R(-0.2, 0.2); frond(plants, top, [Math.cos(a), R(0.35, 0.75), Math.sin(a)], size * R(1.0, 1.3), size * 0.16, size * 0.25, 2, 7); } }
function treeFern(p, size) { const h = size * R(2.0, 4.5); const bend = [R(-0.08, 0.08), R(-0.08, 0.08)]; const top = cylinder(plants, p, h, size * 0.16, size * 0.12, 7, 4, bend);
  const n = 9 + Math.floor(rnd() * 3); for (let i = 0; i < n; i++) { const a = i / n * Math.PI * 2 + R(-0.2, 0.2); frond(plants, top, [Math.cos(a), R(0.15, 0.5), Math.sin(a)], size * R(1.6, 2.1), size * 0.32, size * 0.9, rnd() < 0.5 ? 0 : 14, 7); } }
// 南洋杉一类的高大针叶树：笔直的树干，顶上几层伞状树冠
function araucaria(p, h) { const top = cylinder(plants, p, h, h * 0.025, h * 0.012, 8, 4);
  const layers = 3 + Math.floor(rnd() * 2); for (let k = 0; k < layers; k++) { const t = 1 - k * 0.09; const c = add(p, [0, h * t, 0]); const r = h * (0.13 + k * 0.05); blob(plants, c, r, h * 0.045, r, 8, 0.35, 10, 5); } }
function horsetail(p, size) { const n = 8 + Math.floor(rnd() * 6); for (let i = 0; i < n; i++) { const q = add(p, [R(-0.4, 0.4) * size, 0, R(-0.4, 0.4) * size]); cylinder(plants, q, size * R(0.8, 1.6), size * 0.025, size * 0.012, 4, 7, [R(-0.1, 0.1), R(-0.1, 0.1)]); } }
function rock(p, s) { blob(plants, add(p, [0, s * 0.25, 0]), s * R(0.8, 1.3), s * R(0.45, 0.8), s * R(0.8, 1.3), rnd() < 0.6 ? 5 : 6, 0.3, 9, 5, true); }

const polar = (r, a) => [Math.sin(a) * r, 0, Math.cos(a) * r];
const baseH = (x, z) => { const r = Math.hypot(x, z); if (r < 32) return 0; const t = Math.min(1, (r - 32) / 40); return t * t * (fbm(n2, x * 0.02, z * 0.02, 3) - 0.35) * 8; };
// ---------- 水：一个大湖 + 一条从远处流进湖里的河（和 DinoWorld.kt 里的坐标一致）----------
const LAKE = [-30, 0, 40], LAKE_R = 17;
const RIVER = [[52, -64], [32, -36], [19, -12], [13, 8], [4, 25], [-14, 38]], RIVER_HW = 3.5;
const lakeEdge = (a) => LAKE_R * (1 + Math.sin(a * 3) * 0.07 + Math.cos(a * 5) * 0.04);
function riverDist(x, z) { let best = 1e9;
  for (let i = 0; i < RIVER.length - 1; i++) { const [ax, az] = RIVER[i], [bx, bz] = RIVER[i + 1]; const dx = bx - ax, dz = bz - az; const t = Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz))); best = Math.min(best, Math.hypot(x - ax - dx * t, z - az - dz * t)); }
  return best - RIVER_HW * (1 + 0.15 * Math.sin(x * 0.11 + z * 0.07)); }
const lakeDist = (x, z) => { const dx = x - LAKE[0], dz = z - LAKE[2]; return Math.hypot(dx, dz) - lakeEdge(Math.atan2(dx, dz)); };
const waterDist = (x, z) => Math.min(lakeDist(x, z), riverDist(x, z));
const sstep = (a, b, x) => { const t = Math.max(0, Math.min(1, (x - a) / (b - a))); return t * t * (3 - 2 * t); };
const groundH = (x, z) => { const d = waterDist(x, z); const base = baseH(x, z) * sstep(1, 10, d);
  if (d > 0.6) return base;
  // 岸边缓坡 → 河床 1.4 米深、湖底最深 3.5 米
  const lakeD = lakeDist(x, z), deep = lakeD < riverDist(x, z) ? Math.min(3.5, 0.4 + -lakeD * 0.35) : 1.4;
  return base - deep * sstep(0.6, -2.5, d); };
const onGround = (p) => [p[0], groundH(p[0], p[2]) - 0.02, p[2]];
// 湖：在左前方
const inLake = (p, m = 0) => waterDist(p[0], p[2]) < m;
const place = (rmin, rmax, cnt, fn) => { let k = 0, guard = 0; while (k < cnt && guard++ < cnt * 20) { const r = Math.sqrt(R(rmin * rmin, rmax * rmax)); const p = onGround(polar(r, R(0, Math.PI * 2))); if (inLake(p, 1.5)) continue; fn(p, r); k++; } };
// 孩子身边 4 米内空着；5～30 米是恐龙活动的地方，只放低矮植物
place(4.5, 30, 200, (p) => fern(p, R(0.5, 1.3)));
place(6, 30, 25, (p) => cycad(p, R(0.8, 1.4)));
place(5, 30, 30, (p) => horsetail(p, R(0.9, 1.4)));
place(6, 40, 30, (p) => rock(p, R(0.3, 1.2)));
place(30, 90, 110, (p) => fern(p, R(1.0, 2.0)));
place(18, 70, 34, (p) => treeFern(p, R(1.0, 1.5)));
place(34, 140, 48, (p) => araucaria(p, R(16, 32)));
place(30, 120, 20, (p) => rock(p, R(1.5, 4)));
// 湖边的木贼和蕨
for (let i = 0; i < 40; i++) { const a = R(0, Math.PI * 2); const r = lakeEdge(a) + R(0.8, 3); const p = onGround([LAKE[0] + Math.sin(a) * r, 0, LAKE[2] + Math.cos(a) * r]); if (rnd() < 0.6) horsetail(p, R(1, 1.6)); else fern(p, R(0.8, 1.5)); }
// 河岸：木贼、蕨类、岩石
for (let i = 0; i < RIVER.length - 1; i++) { const [ax, az] = RIVER[i], [bx, bz] = RIVER[i + 1]; const len = Math.hypot(bx - ax, bz - az); const nx = -(bz - az) / len, nz = (bx - ax) / len;
  for (let k = 0; k < len / 2.2; k++) { const t = rnd(); const side = rnd() < 0.5 ? -1 : 1; const off = RIVER_HW + R(0.8, 3.5); const p = onGround([ax + (bx - ax) * t + nx * off * side, 0, az + (bz - az) * t + nz * off * side]);
    if (waterDist(p[0], p[2]) < 0.6 || Math.hypot(p[0], p[2]) < 4.5) continue; const u = rnd(); if (u < 0.45) horsetail(p, R(1, 1.5)); else if (u < 0.85) fern(p, R(0.7, 1.4)); else rock(p, R(0.3, 0.9)); } }
// 火山（正前方偏右，很远）+ 烟柱
const VOL = polar(520, 0.35); const volH = 170, volR = 190;
{ const g = plants; const segs = 28, rings = 6; const idx = [];
  for (let k = 0; k <= rings; k++) { const t = k / rings; const row = [];
    for (let s = 0; s < segs; s++) { const a = s / segs * Math.PI * 2; const rr = volR * (1 - t * 0.86) * (1 + (rnd() - 0.5) * 0.12); const y = volH * t * (1 + (rnd() - 0.5) * 0.06) - (k === rings ? 14 : 0) - 6;
      row.push(g.v([VOL[0] + Math.cos(a) * rr, y, VOL[2] + Math.sin(a) * rr], norm([Math.cos(a), 0.7, Math.sin(a)]), swUV(11))); } idx.push(row); }
  for (let k = 0; k < rings; k++) for (let s = 0; s < segs; s++) { const a = idx[k][s], b = idx[k][(s + 1) % segs], c = idx[k + 1][(s + 1) % segs], d = idx[k + 1][s]; g.tri(a, c, b); g.tri(a, d, c); }
  for (let i = 0; i < 14; i++) { const t = i / 14; blob(plants, [VOL[0] + t * t * 120, volH + 10 + t * 160, VOL[2] - t * 30], 18 + t * 40, 14 + t * 22, 18 + t * 40, 12, 0.3, 9, 5); }
}
// 远山：一圈起伏的山脊（半径 230～330 米）
const hills = new Geo();
{ const segs = 120; const inner = [], outer = [], peak = [];
  for (let s = 0; s <= segs; s++) { const a = s / segs * Math.PI * 2; const h = 12 + Math.pow(fbm(n3, Math.cos(a) * 3 + 10, Math.sin(a) * 3 + 10, 4), 2) * 110; const r0 = 300, r1 = 420;
    const P0 = polar(r0, a), P1 = polar(r1 - 40, a), P2 = polar(r1, a); P1[1] = h; P2[1] = h * 0.6; P0[1] = 0;
    const nrm = norm([-Math.sin(a), 0.8, -Math.cos(a)]);
    inner.push(hills.v(P0, nrm, [0.5, 0.5])); peak.push(hills.v(P1, nrm, [0.5, 0.5])); outer.push(hills.v(P2, [0, 1, 0], [0.5, 0.5])); }
  for (let s = 0; s < segs; s++) { hills.tri(inner[s], peak[s + 1], peak[s]); hills.tri(inner[s], inner[s + 1], peak[s + 1]); hills.tri(peak[s], outer[s + 1], outer[s]); hills.tri(peak[s], peak[s + 1], outer[s + 1]); }
}
// 地面：极坐标网格（60 米以内每 1.25 米一圈、256 份，河岸和湖岸才够圆滑），半径 430 米
const ground = new Geo();
{ const ringsR = []; for (let r = 1.25; r <= 60; r += 1.25) ringsR.push(r); ringsR.push(66, 74, 84, 96, 110, 125, 145, 170, 200, 240, 290, 350, 430); const segs = 256;
  const gv = (p) => { const e = 0.4; const nx = (groundH(p[0] - e, p[2]) - groundH(p[0] + e, p[2])) / (2 * e), nz = (groundH(p[0], p[2] - e) - groundH(p[0], p[2] + e)) / (2 * e);
    return ground.v(p, norm([nx, 1, nz]), [p[0] / 7, p[2] / 7]); };
  const center = gv([0, 0, 0]); const rows = [];
  for (const r of ringsR) { const row = []; for (let s = 0; s < segs; s++) { const a = s / segs * Math.PI * 2; const p = polar(r, a); p[1] = groundH(p[0], p[2]); row.push(gv(p)); } rows.push(row); }
  for (let s = 0; s < segs; s++) ground.tri(center, rows[0][s], rows[0][(s + 1) % segs]);
  for (let k = 0; k < rows.length - 1; k++) for (let s = 0; s < segs; s++) { const a = rows[k][s], b = rows[k][(s + 1) % segs], c = rows[k + 1][(s + 1) % segs], d = rows[k + 1][s]; ground.tri(a, c, b); ground.tri(a, d, c); }
}
// 水面：湖（扇形）+ 河（沿河道的带子），y = 0
const water = new Geo();
{ const segs = 96; const c = water.v([LAKE[0], 0, LAKE[2]], [0, 1, 0], [LAKE[0] / 9, LAKE[2] / 9]); const ring = [];
  for (let s = 0; s < segs; s++) { const a = s / segs * Math.PI * 2; const rr = lakeEdge(a) + 0.8; { const X = LAKE[0] + Math.sin(a) * rr, Z = LAKE[2] + Math.cos(a) * rr; ring.push(water.v([X, 0, Z], [0, 1, 0], [X / 9, Z / 9])); } }
  for (let s = 0; s < segs; s++) water.tri(c, ring[(s + 1) % segs], ring[s]);
  // 河：每 1 米一段
  const pts = []; for (let i = 0; i < RIVER.length - 1; i++) { const [ax, az] = RIVER[i], [bx, bz] = RIVER[i + 1]; const n = Math.ceil(Math.hypot(bx - ax, bz - az)); for (let k = 0; k < n; k++) pts.push([ax + (bx - ax) * k / n, az + (bz - az) * k / n]); }
  pts.push(RIVER[RIVER.length - 1]); let prev = null;
  for (let i = 0; i < pts.length; i++) { const a = pts[Math.max(0, i - 1)], b = pts[Math.min(pts.length - 1, i + 1)]; const len = Math.hypot(b[0] - a[0], b[1] - a[1]); const nx = -(b[1] - a[1]) / len, nz = (b[0] - a[0]) / len;
    const hw = RIVER_HW * (1 + 0.15 * Math.sin(pts[i][0] * 0.11 + pts[i][1] * 0.07)) + 1.0;
    const LX = pts[i][0] + nx * hw, LZ = pts[i][1] + nz * hw, RX = pts[i][0] - nx * hw, RZ = pts[i][1] - nz * hw;
    const l = water.v([LX, 0, LZ], [0, 1, 0], [LX / 9, LZ / 9]), r = water.v([RX, 0, RZ], [0, 1, 0], [RX / 9, RZ / 9]);
    if (prev) { water.tri(prev[0], prev[1], r); water.tri(prev[0], r, l); } prev = [l, r]; }
}
// 岸边：一圈湿泥 + 碎石的带子（贴着地面，向陆地一侧渐隐），让水和草地之间有自然过渡
const shore = new Geo(); const bad = new Set();
function shoreStrip(path, closed, other) { // path: [{x,z,nx,nz,hw}]，n 指向陆地
  const rowsV = [0, 0.35, 0.7, 1]; let prev = null, u = 0;
  const n = path.length;
  for (let i = 0; i <= (closed ? n : n - 1); i++) { const q = path[i % n]; if (i > 0) { const a = path[(i - 1) % n]; u += Math.hypot(q.x - a.x, q.z - a.z) / 4; }
    const row = rowsV.map(v => { const off = q.hw - 0.4 + v * 3.2; const x = q.x + q.nx * off, z = q.z + q.nz * off; const id = shore.v([x, Math.max(groundH(x, z), -0.25) + 0.035, z], [0, 1, 0], [u, v]); if (other(x, z) < 0.5) bad.add(id); return id; });
    const ok = (...ids) => ids.every(id => !bad.has(id));
    if (prev) for (let k = 0; k < rowsV.length - 1; k++) { if (ok(prev[k], row[k + 1], row[k])) shore.tri(prev[k], row[k + 1], row[k]); if (ok(prev[k], prev[k + 1], row[k + 1])) shore.tri(prev[k], prev[k + 1], row[k + 1]); }
    prev = row; } }
{ const segs = 220, lp = []; for (let s = 0; s < segs; s++) { const a = s / segs * Math.PI * 2; lp.push({ x: LAKE[0], z: LAKE[2], nx: Math.sin(a), nz: Math.cos(a), hw: lakeEdge(a) }); }
  shoreStrip(lp, true, riverDist);
  const pts = []; for (let i = 0; i < RIVER.length - 1; i++) { const [ax, az] = RIVER[i], [bx, bz] = RIVER[i + 1]; const n = Math.ceil(Math.hypot(bx - ax, bz - az)); for (let k = 0; k < n; k++) pts.push([ax + (bx - ax) * k / n, az + (bz - az) * k / n]); }
  for (const side of [1, -1]) { const rp = [];
    for (let i = 0; i < pts.length; i++) { const a = pts[Math.max(0, i - 1)], b = pts[Math.min(pts.length - 1, i + 1)]; const len = Math.hypot(b[0] - a[0], b[1] - a[1]);
      const nx = -(b[1] - a[1]) / len * side, nz = (b[0] - a[0]) / len * side; const hw = RIVER_HW * (1 + 0.15 * Math.sin(pts[i][0] * 0.11 + pts[i][1] * 0.07));
      if (lakeDist(pts[i][0], pts[i][1]) < 2) break; rp.push({ x: pts[i][0], z: pts[i][1], nx, nz, hw }); }
    shoreStrip(rp, false, lakeDist); } }
// 岸边贴图（PNG 带透明度）：u 沿岸平铺，v=0 水边、v=1 草地（透明）
const shoreTex = (() => { const W = 256, H = 128; const png = new PNG({ width: W, height: H });
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { const v = y / (H - 1), u = x / W;
    const n = pfbm(p1, u * 16, v * 8, 16, 4), peb = p2(u * 64, v * 32, 64), fine = p3(u * 128, v * 64, 128);
    const wet = 1 - sstep(0.05, 0.55, v);
    let c = mix([118, 100, 74], [84, 70, 52], n); c = mix(c, [52, 44, 34], wet * 0.75);
    if (peb > 0.72) c = mix(c, [150, 145, 132], Math.min(1, (peb - 0.72) * 6) * (0.4 + 0.6 * fine));
    const edge = 0.8 + 0.35 * (n - 0.5); const a = 1 - sstep(edge - 0.35, edge, v);
    const i = (y * W + x) * 4; png.data[i] = cl(c[0] * (0.9 + fine * 0.2)); png.data[i + 1] = cl(c[1] * (0.9 + fine * 0.2)); png.data[i + 2] = cl(c[2] * (0.9 + fine * 0.2)); png.data[i + 3] = cl(a * 255); }
  return new Uint8Array(PNG.sync.write(png)); })();
// 水面贴图：天空倒影的青蓝色 + 细小波纹（可平铺）
const waterTex = jpg(256, 256, (x, y) => { const u = x / 256, v = y / 256;
  const r1 = pfbm(p1, u * 8, v * 2, 8, 4), r2 = pfbm(p2, u * 3, v * 12, 3, 3); const t = Math.pow(Math.max(0, r1 * 0.6 + r2 * 0.6 - 0.35), 1.6);
  return mix([46, 82, 92], [170, 196, 205], Math.min(1, t * 1.8)); });
// ---------- 写 glTF ----------
const doc = new Document(); const buf = doc.createBuffer();
const tex = (bytes, name) => doc.createTexture(name).setImage(bytes).setMimeType('image/jpeg');
const gTex = tex(groundTex, 'ground'), aTex = tex(atlasTex, 'atlas');
const mGround = doc.createMaterial('ground').setBaseColorTexture(gTex).setRoughnessFactor(1).setMetallicFactor(0);
const mPlant = doc.createMaterial('plants').setBaseColorTexture(aTex).setRoughnessFactor(0.92).setMetallicFactor(0).setDoubleSided(true);
const mHaze = doc.createMaterial('hills').setBaseColorFactor([0.30, 0.38, 0.36, 1]).setRoughnessFactor(1).setMetallicFactor(0);
const wTex = tex(waterTex, 'water'), sTex = doc.createTexture('shore').setImage(shoreTex).setMimeType('image/png');
const mWater = doc.createMaterial('water').setBaseColorTexture(wTex).setBaseColorFactor([0.85, 0.95, 1.0, 0.80]).setEmissiveTexture(wTex).setEmissiveFactor([0.30, 0.34, 0.36])
  .setAlphaMode('BLEND').setRoughnessFactor(0.08).setMetallicFactor(0).setDoubleSided(true);
const mShore = doc.createMaterial('shore').setBaseColorTexture(sTex).setAlphaMode('BLEND').setRoughnessFactor(0.85).setMetallicFactor(0);
const scene = doc.createScene('world'); const root = doc.createNode('prehistoric'); scene.addChild(root);
let tris = 0;
// 每个网格最多 65000 个顶点、用 16 位索引（头显上的加载器对超大网格不友好）
function chunks(g) { const out = []; let cur = null, map = null;
  for (let t = 0; t < g.i.length; t += 3) {
    if (!cur || cur.p.length / 3 > 65000 - 3) { cur = new Geo(); map = new Map(); out.push(cur); }
    for (let k = 0; k < 3; k++) { const v = g.i[t + k]; let nv = map.get(v);
      if (nv === undefined) { nv = cur.v(g.p.slice(v * 3, v * 3 + 3), g.n.slice(v * 3, v * 3 + 3), g.uv.slice(v * 2, v * 2 + 2)); map.set(v, nv); }
      cur.i.push(nv); } }
  return out; }
// 和恐龙模型一样的结构：一个节点、一个网格，里面放多个 primitive
const worldMesh = doc.createMesh('prehistoric');
root.setMesh(worldMesh);
for (const [name, g0, mat] of [['ground', ground, mGround], ['plants', plants, mPlant], ['hills', hills, mHaze], ['shore', shore, mShore], ['water', water, mWater]]) {
  chunks(g0).forEach((g, ci) => {
    const prim = doc.createPrimitive().setMaterial(mat)
      .setAttribute('POSITION', doc.createAccessor().setType('VEC3').setArray(new Float32Array(g.p)).setBuffer(buf))
      .setAttribute('NORMAL', doc.createAccessor().setType('VEC3').setArray(new Float32Array(g.n)).setBuffer(buf))
      .setAttribute('TEXCOORD_0', doc.createAccessor().setType('VEC2').setArray(new Float32Array(g.uv)).setBuffer(buf))
      .setIndices(doc.createAccessor().setType('SCALAR').setArray(new Uint16Array(g.i)).setBuffer(buf));
    tris += g.i.length / 3;
    worldMesh.addPrimitive(prim);
  });
}
await new NodeIO().write(OUT, doc); console.log(OUT, 'tris', tris, 'plant verts', plants.p.length / 3);
