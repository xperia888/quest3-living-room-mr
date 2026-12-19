// 用法：node seamfix.mjs 输入.glb 输出.glb（需要 npm i @gltf-transform/core）；CLAWMAT=材质名正则 时把爪子权重抄成最近的皮肤
// 1) 同一位置（<1.5mm）的重复顶点统一骨骼权重（嘴巴切口那里——带 jaw/snout 权重的——不动）
// 2) 名字匹配 CLAWMAT 的 primitive 里的爪子：每个顶点抄最近皮肤顶点的权重（跟着脚趾动，不再分开）
import { NodeIO } from '@gltf-transform/core';
const [src,dst]=process.argv.slice(2); const CLAW=process.env.CLAWMAT?new RegExp(process.env.CLAWMAT):null;
const d=await new NodeIO().read(src); const joints=d.getRoot().listSkins()[0].listJoints().map(j=>j.getName());
const mouthJ=new Set(joints.map((n,i)=>/jaw|snout/i.test(n)?i:-1).filter(i=>i>=0)); const headJ=new Set(joints.map((n,i)=>/jaw|snout|head|neck/i.test(n)?i:-1).filter(i=>i>=0));
const prims=d.getRoot().listMeshes().flatMap(m=>m.listPrimitives());
const all=prims.map((p,pi)=>({p,pi,P:p.getAttribute('POSITION').getArray(),J:p.getAttribute('JOINTS_0').getArray().slice(),W:p.getAttribute('WEIGHTS_0').getArray().slice(),name:p.getMaterial()?.getName()||''}));
const wm=(a,i)=>{const m=new Map();for(let k=0;k<4;k++){const w=a.W[i*4+k];if(w>0)m.set(a.J[i*4+k],(m.get(a.J[i*4+k])||0)+w);}return m;};
const setw=(a,i,m)=>{const e=[...m.entries()].sort((x,y)=>y[1]-x[1]).slice(0,4);const s=e.reduce((t,x)=>t+x[1],0)||1;for(let k=0;k<4;k++){a.J[i*4+k]=e[k]?e[k][0]:0;a.W[i*4+k]=e[k]?e[k][1]/s:0;}};
const has=(m,set,th=0.05)=>[...m.entries()].some(([j,w])=>set.has(j)&&w>th);
let fixedClaw=0;
if(CLAW){ // 爪子
  const skin=all.filter(a=>!CLAW.test(a.name)&&!/mouth|eye|cornea|teeth|tooth/i.test(a.name));
  const cs=0.03,G=new Map(),key=(x,y,z)=>`${Math.floor(x/cs)},${Math.floor(y/cs)},${Math.floor(z/cs)}`;
  for(const a of skin)for(let i=0;i<a.P.length/3;i++){const k=key(a.P[i*3],a.P[i*3+1],a.P[i*3+2]);(G.get(k)||G.set(k,[]).get(k)).push([a,i]);}
  const near=(x,y,z)=>{let best=null,bd=1e9;const cx=Math.floor(x/cs),cy=Math.floor(y/cs),cz=Math.floor(z/cs);for(let r=1;r<=4&&!best;r++)for(let a=-r;a<=r;a++)for(let b=-r;b<=r;b++)for(let c=-r;c<=r;c++)for(const [s,i] of G.get(`${cx+a},${cy+b},${cz+c}`)||[]){const dd=(s.P[i*3]-x)**2+(s.P[i*3+1]-y)**2+(s.P[i*3+2]-z)**2;if(dd<bd){bd=dd;best=[s,i];}}return best;};
  for(const a of all){ if(!CLAW.test(a.name))continue; for(let i=0;i<a.P.length/3;i++){const n=near(a.P[i*3],a.P[i*3+1],a.P[i*3+2]); if(!n)continue; const m=wm(n[0],n[1]); if(has(m,headJ,0.01))continue; setw(a,i,m); fixedClaw++;}}
}
// 重复顶点
const cs=0.0015,G=new Map(),key=(x,y,z)=>`${Math.round(x/cs)},${Math.round(y/cs)},${Math.round(z/cs)}`;
for(const a of all)for(let i=0;i<a.P.length/3;i++){const k=key(a.P[i*3],a.P[i*3+1],a.P[i*3+2]);(G.get(k)||G.set(k,[]).get(k)).push([a,i]);}
let groups=0;
for(const list of G.values()){ if(list.length<2)continue; const ms=list.map(([a,i])=>wm(a,i)); if(ms.some(m=>has(m,mouthJ)))continue;
  if(list.some(([a])=>/teeth|tooth|mouth/i.test(a.name)))continue;
  const avg=new Map(); for(const m of ms)for(const [j,w] of m)avg.set(j,(avg.get(j)||0)+w/ms.length);
  let differ=false; for(const m of ms){let s=0;for(const j of new Set([...m.keys(),...avg.keys()]))s+=Math.abs((m.get(j)||0)-(avg.get(j)||0)); if(s>0.02)differ=true;}
  if(!differ)continue; groups++; for(const [a,i] of list)setw(a,i,avg); }
for(const a of all){a.p.getAttribute('JOINTS_0').setArray(a.J);a.p.getAttribute('WEIGHTS_0').setArray(a.W);}
await new NodeIO().write(dst,d); console.log(dst.split('/').pop(),'seam groups fixed',groups,'claw verts',fixedClaw);
