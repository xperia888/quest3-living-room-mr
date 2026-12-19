// 从 prehistoric.glb 里找出恐龙走不过去的东西（石头、大圆石、树干、树桩、枯树干），画成 0.5 米一格的地图
// 输出 dino/src/main/assets/models/world/obstacles.bin：320×320 字节（场景坐标 x,z 从 -80 到 +80），1 = 有东西
// 用法：node obstacles.mjs <prehistoric.glb> <obstacles.bin>
import fs from 'fs';
import { NodeIO } from '@gltf-transform/core';
import { ALL_EXTENSIONS } from '@gltf-transform/extensions';
const [src, dst] = process.argv.slice(2);
const io = new NodeIO().registerExtensions(ALL_EXTENSIONS); const d = await io.read(src);
const N = 320, CELL = 0.5, O = -80; const g = new Uint8Array(N * N);
const SOLID = /^ph_(rock_moss_set_0\d|boulder_01|dead_tree_trunk|tree_stump_01|island_tree_0\d)$/;
const mark = (x, z) => { const i = Math.floor((x - O) / CELL), j = Math.floor((z - O) / CELL); if (i >= 0 && j >= 0 && i < N && j < N) g[j * N + i] = 1; };
for (const n of d.getRoot().listNodes()) { const m = n.getMesh(); if (!m) continue; const M = n.getWorldMatrix();
  for (const p of m.listPrimitives()) { const name = p.getMaterial()?.getName() || ''; if (!SOLID.test(name)) continue;
    const P = p.getAttribute('POSITION').getArray(), I = p.getIndices().getArray();
    const w = (k) => [M[0] * P[k] + M[4] * P[k + 1] + M[8] * P[k + 2] + M[12], M[1] * P[k] + M[5] * P[k + 1] + M[9] * P[k + 2] + M[13], M[2] * P[k] + M[6] * P[k + 1] + M[10] * P[k + 2] + M[14]];
    for (let t = 0; t < I.length; t += 3) { const A = w(I[t] * 3), B = w(I[t + 1] * 3), C = w(I[t + 2] * 3);
      // 只看离地 1.6 米以下的部分（树冠、高处树枝不挡路）
      if (Math.min(A[1], B[1], C[1]) > 1.6) continue;
      const len = Math.max(Math.hypot(A[0] - B[0], A[2] - B[2]), Math.hypot(B[0] - C[0], B[2] - C[2]), Math.hypot(A[0] - C[0], A[2] - C[2]));
      const s = Math.max(1, Math.ceil(len / 0.2));
      for (let a = 0; a <= s; a++) for (let b = 0; b <= s - a; b++) { const u = a / s, v = b / s, q = 1 - u - v;
        const y = A[1] * u + B[1] * v + C[1] * q; if (y > 1.6) continue; mark(A[0] * u + B[0] * v + C[0] * q, A[2] * u + B[2] * v + C[2] * q); } } } }
let c = 0; for (const x of g) c += x; fs.writeFileSync(dst, g); console.log('blocked cells', c, 'of', N * N);
