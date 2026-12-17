// 远古天空（等距柱状投影 2048×1024）：地平线暖色雾气 → 天顶蓝，积云，太阳光晕
import { createRequire } from 'module'; const require = createRequire(import.meta.url);
const jpeg = require('/tmp/threechk/node_modules/jpeg-js');
let seed = 7; const rnd = () => { seed = (seed * 1664525 + 1013904223) >>> 0; return seed / 4294967296; };
const P = 128; const g = new Float32Array(P * P).map(() => rnd()); const sm = t => t * t * (3 - 2 * t);
const nz = (x, y) => { const xi = Math.floor(x), yi = Math.floor(y), fx = sm(x - xi), fy = sm(y - yi); const a = (i, j) => g[(((j % P) + P) % P) * P + (((i % P) + P) % P)]; return a(xi, yi) * (1 - fx) * (1 - fy) + a(xi + 1, yi) * fx * (1 - fy) + a(xi, yi + 1) * (1 - fx) * fy + a(xi + 1, yi + 1) * fx * fy; };
const fbm = (x, y) => { let s = 0, a = 0.5, f = 1; for (let i = 0; i < 5; i++) { s += a * nz(x * f, y * f); a *= 0.5; f *= 2; } return s; };
const W = 2048, H = 1024; const d = Buffer.alloc(W * H * 4);
const sun = (() => { const v = [1, 3, -2]; const l = Math.hypot(...v); return v.map(x => x / l); })(); // 和 DinoActivity 里的太阳方向一致（光从这里照下来）
for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
  const lon = x / W * Math.PI * 2, lat = Math.PI / 2 - y / H * Math.PI; const dir = [Math.cos(lat) * Math.sin(lon), Math.sin(lat), Math.cos(lat) * Math.cos(lon)];
  const h = Math.max(0, dir[1]);
  let c = [0.86, 0.80, 0.68].map((v, i) => v + ([0.30, 0.50, 0.80][i] - v) * Math.pow(h, 0.55));
  if (dir[1] < 0) c = [0.55, 0.50, 0.40];
  // 云：只在地平线以上，投影到天空平面
  if (dir[1] > 0.02) { const k = 1 / (dir[1] + 0.12); const u = dir[0] * k * 2.2 + 50, v = dir[2] * k * 2.2 + 50;
    let cv = fbm(u, v); cv = Math.max(0, Math.min(1, (cv - 0.52) * 3.2)) * Math.min(1, (dir[1] - 0.02) * 8) * (1 - Math.pow(h, 3) * 0.5);
    const shade = 0.85 + 0.15 * fbm(u * 2 + 9, v * 2 + 9); c = c.map((v, i) => v + ([0.97, 0.95, 0.92][i] * shade - v) * cv); }
  const sd = dir[0] * sun[0] + dir[1] * sun[1] + dir[2] * sun[2];
  const glow = Math.pow(Math.max(0, sd), 64) * 0.6 + Math.pow(Math.max(0, sd), 900) * 2.5; c = c.map((v, i) => v + glow * [1, 0.92, 0.75][i]);
  const i = (y * W + x) * 4; for (let k = 0; k < 3; k++) d[i + k] = Math.max(0, Math.min(255, Math.round(c[k] * 255))); d[i + 3] = 255;
}
require('fs').writeFileSync(process.argv[2] || '/tmp/world/sky.jpg', jpeg.encode({ data: d, width: W, height: H }, 85).data); console.log('sky ok');
