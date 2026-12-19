// 水面/湿泥岸的三角形全部翻成朝上（Quest 的 glTF 渲染器不管 doubleSided，朝下的面从上面看不到 → 看不到湖）
// 用法：node faceup.mjs prehistoric.glb  （原地修改）
import { NodeIO } from '@gltf-transform/core';
import { ALL_EXTENSIONS } from '@gltf-transform/extensions';
const f = process.argv[2]; const io = new NodeIO().registerExtensions(ALL_EXTENSIONS); const d = await io.read(f);
for (const me of d.getRoot().listMeshes()) for (const p of me.listPrimitives()) {
  const n = p.getMaterial()?.getName(); if (!/^(water|shore)$/.test(n)) continue;
  const P = p.getAttribute('POSITION').getArray(), idx = p.getIndices(), I = idx.getArray(); let k = 0;
  for (let t = 0; t < I.length; t += 3) { const a = I[t] * 3, b = I[t + 1] * 3, c = I[t + 2] * 3;
    const ny = (P[b + 2] - P[a + 2]) * (P[c] - P[a]) - (P[b] - P[a]) * (P[c + 2] - P[a + 2]);
    if (ny < 0) { const x = I[t + 1]; I[t + 1] = I[t + 2]; I[t + 2] = x; k++; } }
  idx.setArray(I); console.log(n, 'flipped', k);
}
await io.write(f, d);
