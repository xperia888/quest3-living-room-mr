// 程序化生成"远古世界"场景：地面、蕨类、苏铁、树蕨、南洋杉、木贼、岩石、湖、远山、火山
// 输出 prehistoric.glb（原点 = 孩子站的位置，+Z 朝前；单位米）
import { Document, NodeIO } from '/tmp/threechk/node_modules/@gltf-transform/core/dist/index.js';
import { createRequire } from 'module';
const require = createRequire(import.meta.url);
const { PNG } = require('/tmp/threechk/node_modules/pngjs');
const jpeg = require('/tmp/threechk/node_modules/jpeg-js');
const OUT = process.argv[2] || '/tmp/world/prehistoric.glb';
const fs = require('fs');
const sharp = require('/tmp/threechk/node_modules/sharp');
// Poly Haven 实景素材：先运行 phprep.mjs 生成零件库（PH_DIR），原始素材在 tools/world/polyhaven/（CC0）
const PH_DIR = process.env.PH_DIR || '/tmp/world/ph';
const PH_SRC = new URL('./polyhaven/', import.meta.url).pathname;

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
// 地面（实景）：Poly Haven 的草地、红土嫩芽、苔藓碎石三种照片贴图，用可平铺的噪声混在一起，
// 烘成一张 2048 像素、代表 12 米见方的平铺贴图（每种照片在里面重复 4×4 次，即每 3 米一块）；法线贴图同样混合。
const GT = 2048, GREP = 4, GPX = GT / GREP;
async function rawTex(id, kind) { const f = PH_SRC + id + '/' + id + '_' + kind + '_1k.jpg'; return sharp(f).resize(GPX, GPX).removeAlpha().raw().toBuffer(); }
const gIds = ['rocky_terrain_02', 'brown_mud_leaves_01', 'coast_sand_rocks_02']; // 草地为主，夹杂红土嫩芽、长苔藓的碎石
const gDiff = await Promise.all(gIds.map(id => rawTex(id, 'diff'))), gNor = await Promise.all(gIds.map(id => rawTex(id, 'nor_gl')));
const gBlend = (bufs, x, y) => {
  const u = x / GT * 6, v = y / GT * 6; // 遮罩：周期 6 个噪声格 = 一张贴图
  const m1 = pfbm(p1, u, v, 6, 4), m2 = pfbm(p2, u + 3.1, v + 1.7, 6, 4);
  const wMud = Math.max(0, Math.min(1, (m1 - 0.50) * 5)), wGrass = Math.max(0, Math.min(1, (m2 - 0.52) * 5)) * (1 - wMud * 0.5);
  const w = [Math.max(0, 1 - wMud - wGrass), wMud, wGrass]; const sx = x % GPX, sy = y % GPX, i = (sy * GPX + sx) * 3;
  return [0, 1, 2].map(c => w[0] * bufs[0][i + c] + w[1] * bufs[1][i + c] + w[2] * bufs[2][i + c]);
};
const groundTex = jpg(GT, GT, (x, y) => gBlend(gDiff, x, y).map(cl));
const groundNor = jpg(GT, GT, (x, y) => gBlend(gNor, x, y).map(cl));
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
const LAKE = [-20, 0, 26], LAKE_R = 14;
const RIVER = [[52, -64], [32, -36], [19, -12], [13, 8], [3, 18], [-8, 25]], RIVER_HW = 3.5;
// "走一走"能去的地方（和 DinoWorld.kt 的 SPOTS 一致）：起点、湖边、河边；这些地方周围 3.5 米不放植物
const SPOTS = [[0, 0], [-20, 8], [22, -2]];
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
const nearSpot = (p, m) => SPOTS.some(([x, z]) => Math.hypot(p[0] - x, p[2] - z) < m);
const place = (rmin, rmax, cnt, fn) => { let k = 0, guard = 0; while (k < cnt && guard++ < cnt * 20) { const r = Math.sqrt(R(rmin * rmin, rmax * rmax)); const p = onGround(polar(r, R(0, Math.PI * 2))); if (inLake(p, 1.5) || nearSpot(p, 3.5)) continue; fn(p, r); k++; } };
// ---------- Poly Haven 实景零件：按材质合并成大网格 ----------
const PH = JSON.parse(fs.readFileSync(PH_DIR + '/ph.json', 'utf8'));
const phGeos = new Map();
const phG = (key, diff, nor, kind) => { let e = phGeos.get(key); if (!e) { e = { g: new Geo(), diff, nor, kind }; phGeos.set(key, e); } return e.g; };
let phTris = 0;
function ph(id0, p, scale, vi = -1, yaw = R(0, Math.PI * 2), lo = false) {
  // 离任何一个"走一走"的地方 20 米以外用减面更多的版本（_lo）
  const id = (lo || !nearSpot(p, 20)) && PH[id0 + '_lo'] ? id0 + '_lo' : id0;
  const vs = PH[id]; const v = vs[vi >= 0 ? vi % vs.length : Math.floor(rnd() * vs.length)];
  const cy = Math.cos(yaw), sy = Math.sin(yaw);
  const tf = (x, y, z) => [p[0] + (x * cy + z * sy) * scale, p[1] + y * scale, p[2] + (-x * sy + z * cy) * scale];
  const tn = (x, y, z) => [x * cy + z * sy, y, -x * sy + z * cy];
  for (const part of v.parts) {
    if (part.leaf) { leafCards(part.leafPts, tf, scale); continue; }
    const g = phG(part.mat.replace(/_lo$/, ''), part.diff, part.nor, 'solid'); const base = g.p.length / 3;
    for (let k = 0; k < part.p.length; k += 3) { g.p.push(...tf(part.p[k], part.p[k + 1], part.p[k + 2])); g.n.push(...tn(part.n[k], part.n[k + 1], part.n[k + 2])); }
    for (const u of part.uv) g.uv.push(u);
    for (const x of part.i) g.i.push(base + x);
    phTris += part.i.length / 3;
  }
  return v;
}
// 树叶：真实树叶的照片做成的插片（cards/leafcards.png），每个有树叶的 0.35 米格子放两片交叉的插片
function leafCards(pts, tf, scale) {
  const g = phG('leafcards', 'leafcards.png', null, 'leaf');
  const W = pts.map(q => tf(q[0], q[1], q[2])); const c0 = W.reduce((a, w) => add(a, mul(w, 1 / W.length)), [0, 0, 0]);
  const S = 0.42 * scale;
  W.forEach((c, k) => {
    if (pts[k][3] < 60 && rnd() < 0.4) return;
    const n = norm(add(norm(sub(c, c0)), [0, 0.9, 0])); const u0 = rnd() < 0.5 ? 0 : 0.5;
    for (let q = 0; q < 2; q++) {
      const a = R(0, Math.PI); const d = [Math.cos(a), q === 1 ? R(-0.6, 0.6) : R(-0.15, 0.15), Math.sin(a)];
      const up = q === 1 ? norm(cross(d, [Math.sin(a), 0, -Math.cos(a)])) : norm(cross([Math.sin(a), 0, -Math.cos(a)], d));
      const s2 = S * R(0.85, 1.2);
      const A = add(c, add(mul(d, -s2), mul(up, s2))), B = add(c, add(mul(d, s2), mul(up, s2))), C = add(c, add(mul(d, s2), mul(up, -s2))), D = add(c, add(mul(d, -s2), mul(up, -s2)));
      const ia = g.v(A, n, [u0, 0]), ib = g.v(B, n, [u0 + 0.5, 0]), ic = g.v(C, n, [u0 + 0.5, 1]), id = g.v(D, n, [u0, 1]);
      g.tri(ia, ib, ic); g.tri(ia, ic, id); phTris += 2;
    }
  });
}
const phRock = (p, s) => ph(rnd() < 0.5 ? 'rock_moss_set_01' : 'rock_moss_set_02', [p[0], p[1] - 0.08 * s, p[2]], s);
const phFern = (p, s) => ph('fern_02', p, s);
const phReeds = (p, s) => ph(rnd() < 0.5 ? 'grass_medium_01' : 'grass_medium_02', p, s, -1, R(0, Math.PI * 2), true);
const phTree = (p, s) => ph(['island_tree_01', 'island_tree_02', 'island_tree_03'][Math.floor(rnd() * 3)], p, s);
// 孩子身边 4 米内空着；5～30 米是恐龙活动的地方，只放低矮植物和石头
place(4.5, 30, 55, (p) => phFern(p, R(1.8, 3.0)));          // 鸟巢蕨一类的大叶蕨（真实素材放大到 0.5～1.3 米，不挡孩子视线）
place(5, 30, 50, (p) => phReeds(p, R(2.2, 3.6)));           // 草丛
// 地被：满地真实的小草丛（减面版），盖住地面贴图的平铺感
place(2.5, 28, 240, (p) => ph(rnd() < 0.5 ? 'grass_medium_01' : 'grass_medium_02', p, R(1.8, 3.2), -1, R(0, 6.28), true));
for (const [sx, sz] of SPOTS.slice(1)) for (let i = 0; i < 60; i++) { const a = R(0, 6.28), r = R(2.5, 12); const p = onGround([sx + Math.sin(a) * r, 0, sz + Math.cos(a) * r]); if (waterDist(p[0], p[2]) > 0.6) ph(rnd() < 0.5 ? 'grass_medium_01' : 'grass_medium_02', p, R(1.8, 3.2), -1, R(0, 6.28), true); }
place(6, 30, 10, (p) => cycad(p, R(0.8, 1.4)));
place(6, 40, 22, (p) => phRock(p, R(0.35, 0.9)));
place(8, 40, 4, (p) => ph('boulder_01', [p[0], p[1] - 0.1, p[2]], R(0.8, 1.4)));
place(8, 45, 8, (p) => ph(rnd() < 0.5 ? 'tree_stump_01' : 'dead_tree_trunk', p, R(1.2, 2.2)));
place(6, 30, 18, (p) => ph(rnd() < 0.6 ? 'shrub_03' : 'shrub_04', p, R(2.5, 4)));
place(30, 90, 40, (p) => ph('fern_02', p, R(3.5, 6), -1, R(0, 6.28), true));
place(18, 70, 14, (p) => treeFern(p, R(1.0, 1.5)));
// 大树：真实的树（Poly Haven 岛屿树）放大 2～3.5 倍，像 7～17 米的大树
place(20, 110, 36, (p) => phTree(p, R(2.0, 3.5)));
place(30, 120, 14, (p) => phRock(p, R(1.5, 3.5)));
// 湖边：芦苇一样的高草、蕨、石头
for (let i = 0; i < 46; i++) { const a = R(0, Math.PI * 2); const r = lakeEdge(a) + R(0.6, 3.5); const p = onGround([LAKE[0] + Math.sin(a) * r, 0, LAKE[2] + Math.cos(a) * r]); const u = rnd(); if (u < 0.55) phReeds(p, R(4, 6.5)); else if (u < 0.85) phFern(p, R(2.5, 3.5)); else phRock(p, R(0.3, 0.7)); }
// 河岸：同上
for (let i = 0; i < RIVER.length - 1; i++) { const [ax, az] = RIVER[i], [bx, bz] = RIVER[i + 1]; const len = Math.hypot(bx - ax, bz - az); const nx = -(bz - az) / len, nz = (bx - ax) / len;
  for (let k = 0; k < len / 2.0; k++) { const t = rnd(); const side = rnd() < 0.5 ? -1 : 1; const off = RIVER_HW + R(0.6, 3.5); const p = onGround([ax + (bx - ax) * t + nx * off * side, 0, az + (bz - az) * t + nz * off * side]);
    if (waterDist(p[0], p[2]) < 0.5 || Math.hypot(p[0], p[2]) < 4.5) continue; const u = rnd(); if (u < 0.5) phReeds(p, R(4, 6)); else if (u < 0.82) phFern(p, R(2.2, 3.4)); else phRock(p, R(0.3, 0.8)); } }
console.log('poly haven tris', phTris, [...phGeos].map(([k, e]) => k + ':' + Math.round(e.g.i.length / 3000) + 'k').join(' '));
// 火山（正前方偏右，很远）+ 烟柱
const VOL = polar(520, 0.35); const volH = 170, volR = 190;
{ const g = plants; const segs = 28, rings = 6; const idx = [];
  for (let k = 0; k <= rings; k++) { const t = k / rings; const row = [];
    for (let s = 0; s < segs; s++) { const a = s / segs * Math.PI * 2; const rr = volR * (1 - t * 0.86) * (1 + (rnd() - 0.5) * 0.12); const y = volH * t * (1 + (rnd() - 0.5) * 0.06) - (k === rings ? 14 : 0) - 6;
      row.push(g.v([VOL[0] + Math.cos(a) * rr, y, VOL[2] + Math.sin(a) * rr], norm([Math.cos(a), 0.7, Math.sin(a)]), swUV(11))); } idx.push(row); }
  for (let k = 0; k < rings; k++) for (let s = 0; s < segs; s++) { const a = idx[k][s], b = idx[k][(s + 1) % segs], c = idx[k + 1][(s + 1) % segs], d = idx[k + 1][s]; g.tri(a, c, b); g.tri(a, d, c); }
  // （烟柱去掉了：用几何球堆出来的烟看起来很假）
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
    return ground.v(p, norm([nx, 1, nz]), [p[0] / 12, p[2] / 12]); };
  const center = gv([0, 0, 0]); const rows = [];
  for (const r of ringsR) { const row = []; for (let s = 0; s < segs; s++) { const a = s / segs * Math.PI * 2; const p = polar(r, a); p[1] = groundH(p[0], p[2]); row.push(gv(p)); } rows.push(row); }
  for (let s = 0; s < segs; s++) ground.tri(center, rows[0][s], rows[0][(s + 1) % segs]);
  for (let k = 0; k < rows.length - 1; k++) for (let s = 0; s < segs; s++) { const a = rows[k][s], b = rows[k][(s + 1) % segs], c = rows[k + 1][(s + 1) % segs], d = rows[k + 1][s]; ground.tri(a, c, b); ground.tri(a, d, c); }
}
// 水面：湖（扇形）+ 河（沿河道的带子），y = 0
const water = new Geo();
{ const segs = 96; const c = water.v([LAKE[0], 0.04, LAKE[2]], [0, 1, 0], [LAKE[0] / 9, LAKE[2] / 9]); const ring = [];
  for (let s = 0; s < segs; s++) { const a = s / segs * Math.PI * 2; const rr = lakeEdge(a) + 0.8; { const X = LAKE[0] + Math.sin(a) * rr, Z = LAKE[2] + Math.cos(a) * rr; ring.push(water.v([X, 0.04, Z], [0, 1, 0], [X / 9, Z / 9])); } }
  for (let s = 0; s < segs; s++) water.tri(c, ring[s], ring[(s + 1) % segs]);
  // 河：每 1 米一段
  const pts = []; for (let i = 0; i < RIVER.length - 1; i++) { const [ax, az] = RIVER[i], [bx, bz] = RIVER[i + 1]; const n = Math.ceil(Math.hypot(bx - ax, bz - az)); for (let k = 0; k < n; k++) pts.push([ax + (bx - ax) * k / n, az + (bz - az) * k / n]); }
  pts.push(RIVER[RIVER.length - 1]); let prev = null;
  for (let i = 0; i < pts.length; i++) { const a = pts[Math.max(0, i - 1)], b = pts[Math.min(pts.length - 1, i + 1)]; const len = Math.hypot(b[0] - a[0], b[1] - a[1]); const nx = -(b[1] - a[1]) / len, nz = (b[0] - a[0]) / len;
    const hw = RIVER_HW * (1 + 0.15 * Math.sin(pts[i][0] * 0.11 + pts[i][1] * 0.07)) + 1.0;
    const LX = pts[i][0] + nx * hw, LZ = pts[i][1] + nz * hw, RX = pts[i][0] - nx * hw, RZ = pts[i][1] - nz * hw;
    const l = water.v([LX, 0.04, LZ], [0, 1, 0], [LX / 9, LZ / 9]), r = water.v([RX, 0.04, RZ], [0, 1, 0], [RX / 9, RZ / 9]);
    if (prev) { water.tri(prev[0], r, prev[1]); water.tri(prev[0], l, r); } prev = [l, r]; }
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
const gTex = tex(groundTex, 'ground'), aTex = tex(atlasTex, 'atlas'), gnTex = tex(groundNor, 'ground_nor');
const mGround = doc.createMaterial('ground').setBaseColorTexture(gTex).setNormalTexture(gnTex).setRoughnessFactor(1).setMetallicFactor(0);
// Poly Haven 零件的材质：贴图都缩到 512（树叶插片 1024×512，带透明）
const phMats = [];
for (const [key, e] of phGeos) {
  const file = e.kind === 'leaf' ? new URL('./cards/leafcards.png', import.meta.url).pathname : PH_DIR + '/tex/' + e.diff;
  const t = doc.createTexture(key).setImage(new Uint8Array(fs.readFileSync(file))).setMimeType(file.endsWith('.png') ? 'image/png' : 'image/jpeg');
  const m = doc.createMaterial('ph_' + key).setBaseColorTexture(t).setRoughnessFactor(0.9).setMetallicFactor(0);
  if (e.nor) m.setNormalTexture(doc.createTexture(key + '_nor').setImage(new Uint8Array(fs.readFileSync(PH_DIR + '/tex/' + e.nor))).setMimeType('image/jpeg'));
  if (e.kind === 'leaf' || /fern|shrub|grass/.test(key)) m.setDoubleSided(true);
  if (e.kind === 'leaf') m.setAlphaMode('MASK').setAlphaCutoff(0.5);
  phMats.push(['ph_' + key, e.g, m]);
}
const mPlant = doc.createMaterial('plants').setBaseColorTexture(aTex).setRoughnessFactor(0.92).setMetallicFactor(0).setDoubleSided(true);
const mHaze = doc.createMaterial('hills').setBaseColorFactor([0.25, 0.31, 0.32, 1]).setRoughnessFactor(1).setMetallicFactor(0);
// 水面用 water.jpg（深蓝 + 天光倒影波纹，可平铺）；颜色太暗会被看成地面
const wTex = tex(new Uint8Array(fs.readFileSync(new URL('./water.jpg', import.meta.url).pathname)), 'water'), sTex = doc.createTexture('shore').setImage(shoreTex).setMimeType('image/png');
const mWater = doc.createMaterial('water').setBaseColorTexture(wTex).setBaseColorFactor([0.35, 0.45, 0.5, 1]).setEmissiveTexture(wTex).setEmissiveFactor([0.95, 1.0, 1.0])
  // 不透明、粗糙、靠自发光显色：Quest 上光滑的水面会整片反射环境光，看起来像地面
  .setAlphaMode("OPAQUE").setRoughnessFactor(0.9).setMetallicFactor(0).setDoubleSided(true);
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
for (const [name, g0, mat] of [['ground', ground, mGround], ['plants', plants, mPlant], ['hills', hills, mHaze], ['shore', shore, mShore], ...phMats, ['water', water, mWater]]) {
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
// 生成后再跑一次：node faceup.mjs <OUT>（把湿泥岸朝下的三角形翻成朝上；Quest 不管 doubleSided）
// 然后把水面拆成单独的 water.glb（材质只用颜色贴图、单面、粗糙；放在大地模型里时 Quest 上不显示），远山 hills 去掉，
// 大地存成 prehistoric_v3.glb；再跑 node obstacles.mjs 生成障碍地图。
