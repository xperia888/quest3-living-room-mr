// 把 Poly Haven 原始素材（tools/world/polyhaven/）减面、整理成 gen.mjs 能直接摆放的"零件库"：
//   输出 OUT_DIR/ph.json（每个零件：按材质分组的顶点/法线/UV/索引，原点在底部中心、单位米）
//   和 OUT_DIR/tex/*.jpg（缩到 512 的贴图）。树叶另由 leafcards（见 gen.mjs）换成插片。
// 用法：node phprep.mjs [OUT_DIR]   需要 @gltf-transform/core、@gltf-transform/extensions、meshoptimizer、sharp
import { NodeIO } from '/tmp/threechk/node_modules/@gltf-transform/core/dist/index.js';
import { ALL_EXTENSIONS } from '/tmp/threechk/node_modules/@gltf-transform/extensions/dist/index.js';
import { MeshoptSimplifier } from '/tmp/threechk/node_modules/meshoptimizer/index.js';
import { createRequire } from 'module';
import fs from 'fs';
import path from 'path';
const require = createRequire(import.meta.url);
const sharp = require('/tmp/threechk/node_modules/sharp');
const SRC = path.join(path.dirname(new URL(import.meta.url).pathname), 'polyhaven');
const OUT = process.argv[2] || '/tmp/world/ph';
fs.mkdirSync(OUT + '/tex', { recursive: true });
await MeshoptSimplifier.ready;
const io = new NodeIO().registerExtensions(ALL_EXTENSIONS);

// 每个素材：要哪些变体（节点名正则）、每个变体减到多少三角形、哪些材质当"树叶"单独处理
const PLAN = [
  { id: 'fern_02', tris: 1100 },
  { id: 'shrub_03', tris: 900 },
  { id: 'shrub_04', tris: 1600 },
  { id: 'grass_medium_01', nodes: /mid_|large_|tall_/, tris: 700 },
  { id: 'grass_medium_02', nodes: /_c$|_d$|_e$/, tris: 700 },
  { id: 'rock_moss_set_01', tris: 900 },
  { id: 'rock_moss_set_02', tris: 800 },
  { id: 'boulder_01', tris: 1600 },
  { id: 'tree_stump_01', tris: 1400 },
  { id: 'dead_tree_trunk', tris: 1600 },
  { id: 'island_tree_01', tris: 3000, leaves: /leaves/ },
  { id: 'island_tree_02', tris: 3000, leaves: /leaves/ },
  { id: 'island_tree_03', tris: 3000, leaves: /leaves/ },
];

const mul = (m, v, w) => [m[0] * v[0] + m[4] * v[1] + m[8] * v[2] + m[12] * w, m[1] * v[0] + m[5] * v[1] + m[9] * v[2] + m[13] * w, m[2] * v[0] + m[6] * v[1] + m[10] * v[2] + m[14] * w];
const texDone = new Map();
async function texOut(tex, name, size = 512) {
  if (!tex) return null;
  const file = name + '.jpg';
  if (texDone.has(file)) return file;
  await sharp(Buffer.from(tex.getImage())).resize(size, size, { fit: 'fill' }).jpeg({ quality: 85 }).toFile(OUT + '/tex/' + file);
  texDone.set(file, file);
  return file;
}

function simplifyGroup(g, target) {
  const tris = g.i.length / 3;
  if (tris <= target) return g;
  const pos = new Float32Array(g.p);
  const idx = new Uint32Array(g.i);
  let error = 0.01, out = idx;
  for (let k = 0; k < 8; k++) {
    const [r] = MeshoptSimplifier.simplify(idx, pos, 3, Math.max(3, Math.floor(target * 3 / 3) * 3), error, []);
    out = r;
    if (r.length / 3 <= target * 1.3) break;
    error *= 2;
  }
  // 贴图接缝太多、普通减面减不下去时，用"粗略"减面
  if (out.length / 3 > target * 1.5) out = MeshoptSimplifier.simplifySloppy(idx, pos, 3, null, target * 3, 0.05)[0] || out;
  // 去掉没用到的顶点
  const map = new Map(), ng = { p: [], n: [], uv: [], i: [] };
  for (const v of out) { let nv = map.get(v); if (nv === undefined) { nv = map.size; map.set(v, nv); ng.p.push(g.p[v * 3], g.p[v * 3 + 1], g.p[v * 3 + 2]); ng.n.push(g.n[v * 3], g.n[v * 3 + 1], g.n[v * 3 + 2]); ng.uv.push(g.uv[v * 2], g.uv[v * 2 + 1]); } ng.i.push(nv); }
  return ng;
}

const lib = {};
for (const [LOD, suffix] of [[1, ''], [0.33, '_lo']]) for (const plan of PLAN) {
  const file = fs.readdirSync(path.join(SRC, plan.id)).find(f => f.endsWith('.gltf'));
  const doc = await io.read(path.join(SRC, plan.id, file));
  const root = doc.getRoot();
  const variants = [];
  for (const node of root.listScenes()[0].listChildren()) {
    if (plan.nodes && !plan.nodes.test(node.getName())) continue;
    const groups = new Map(); // material -> geo
    node.traverse(nd => {
      const mesh = nd.getMesh(); if (!mesh) return;
      const M = nd.getWorldMatrix();
      for (const prim of mesh.listPrimitives()) {
        const mat = prim.getMaterial();
        let g = groups.get(mat); if (!g) { g = { p: [], n: [], uv: [], i: [] }; groups.set(mat, g); }
        const P = prim.getAttribute('POSITION').getArray(), N = prim.getAttribute('NORMAL')?.getArray(), U = prim.getAttribute('TEXCOORD_0')?.getArray();
        const base = g.p.length / 3, cnt = P.length / 3;
        for (let v = 0; v < cnt; v++) {
          g.p.push(...mul(M, [P[v * 3], P[v * 3 + 1], P[v * 3 + 2]], 1));
          const nn = N ? mul(M, [N[v * 3], N[v * 3 + 1], N[v * 3 + 2]], 0) : [0, 1, 0]; const l = Math.hypot(...nn) || 1; g.n.push(nn[0] / l, nn[1] / l, nn[2] / l);
          g.uv.push(U ? U[v * 2] : 0, U ? U[v * 2 + 1] : 0);
        }
        const I = prim.getIndices()?.getArray(); if (I) for (const x of I) g.i.push(base + x); else for (let v = 0; v < cnt; v++) g.i.push(base + v);
      }
    });
    // 原点 = 底部中心
    let mn = [1e9, 1e9, 1e9], mx = [-1e9, -1e9, -1e9];
    for (const g of groups.values()) for (let k = 0; k < g.p.length; k += 3) for (let a = 0; a < 3; a++) { mn[a] = Math.min(mn[a], g.p[k + a]); mx[a] = Math.max(mx[a], g.p[k + a]); }
    const c = [(mn[0] + mx[0]) / 2, mn[1], (mn[2] + mx[2]) / 2];
    const parts = [];
    const totalTris = [...groups.entries()].filter(([m]) => !(plan.leaves && plan.leaves.test(m.getName()))).reduce((t, [, g]) => t + g.i.length / 3, 0);
    for (const [mat, g0] of groups) {
      for (let k = 0; k < g0.p.length; k += 3) { g0.p[k] -= c[0]; g0.p[k + 1] -= c[1]; g0.p[k + 2] -= c[2]; }
      const isLeaf = plan.leaves && plan.leaves.test(mat.getName());
      const target = Math.max(60, Math.round(plan.tris * LOD * (g0.i.length / 3) / totalTris));
      const g = isLeaf ? g0 : simplifyGroup(g0, target);
      const base = mat.getName();
      parts.push({ mat: base, leaf: !!isLeaf, diff: await texOut(mat.getBaseColorTexture(), base + '_diff'), nor: isLeaf ? null : await texOut(mat.getNormalTexture(), base + '_nor'),
        p: isLeaf ? null : g.p.map(v => +v.toFixed(4)), n: isLeaf ? null : g.n.map(v => +v.toFixed(3)), uv: isLeaf ? null : g.uv.map(v => +v.toFixed(4)), i: isLeaf ? null : g.i,
        leafPts: isLeaf ? leafPoints(g) : null, tris: isLeaf ? 0 : g.i.length / 3 });
    }
    variants.push({ name: node.getName(), size: [mx[0] - mn[0], mx[1] - mn[1], mx[2] - mn[2]], parts });
  }
  lib[plan.id + suffix] = variants;
  console.log(plan.id + suffix, variants.map(v => `${v.name}:${v.parts.reduce((t, p) => t + p.tris, 0)}t h=${v.size[1].toFixed(2)}`).join(' '));
}
// 树叶：每 0.35 米一个格子，记下格子里树叶的中心和数量（gen.mjs 用它摆插片）
function leafPoints(g) {
  const cs = 0.35, cells = new Map();
  for (let t = 0; t < g.i.length; t += 3) { const a = g.i[t] * 3; const x = g.p[a], y = g.p[a + 1], z = g.p[a + 2]; const k = `${Math.floor(x / cs)},${Math.floor(y / cs)},${Math.floor(z / cs)}`;
    let c = cells.get(k); if (!c) { c = [0, 0, 0, 0]; cells.set(k, c); } c[0] += x; c[1] += y; c[2] += z; c[3]++; }
  const out = []; for (const c of cells.values()) if (c[3] >= 30) out.push([+(c[0] / c[3]).toFixed(3), +(c[1] / c[3]).toFixed(3), +(c[2] / c[3]).toFixed(3), c[3]]);
  return out;
}
fs.writeFileSync(OUT + '/ph.json', JSON.stringify(lib));
console.log('wrote', OUT + '/ph.json', (fs.statSync(OUT + '/ph.json').size / 1e6).toFixed(1), 'MB');
